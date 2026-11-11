# 웹 보안 설정: 로그인, 세션, CSRF, 비밀값

> 처음 보는 사람을 위한 기초 문서다. 다 읽고 나면 Dumm2의 [보안 설정](../../backend/src/main/java/dev/moon5/dumm2/auth/SecurityConfig.java)이 어떤 요청을 열고 막는지 설명하고, 401과 403을 구분하고, 비밀번호가 저장소에 들어가지 않는 경로를 따라갈 수 있다. 모르는 용어는 [용어집](../glossary.md)에서 찾는다.

## 왜 필요한가

MES의 쓰기 요청은 생산 기록을 바꾼다. 실적을 등록하고, ERP 오더를 열고, 재전송을 누른다. 그래서 세 가지를 막아야 한다.

1. **아무나 쓰기 요청을 보내는 것.** 로그인한 사람만 쓰게 한다.
2. **로그인한 사람의 브라우저를 다른 사이트가 이용하는 것.** 작업자가 MES에 로그인한 채 다른 탭에서 악성 페이지를 열었다고 하자. 그 페이지가 몰래 MES로 요청을 보내면, 브라우저는 MES의 로그인 쿠키를 자동으로 붙여 보낸다. 이것이 CSRF 공격이다.
3. **비밀번호가 새는 것.** 저장소, 이미지, 로그에 비밀번호가 들어가지 않게 한다.

## 핵심 개념

| 개념 | 한 줄 설명 |
|---|---|
| 인증 | "누구인가"를 확인한다. Dumm2는 아이디·비밀번호 로그인이다 |
| 인가 | "이 일을 해도 되는가"를 판단한다. 예: 로그인했는가, 이 글의 작성자인가 |
| 세션 | 로그인에 성공하면 서버가 "이 사람은 demo다"를 기억해 두는 저장소. Dumm2는 앱 메모리에 둔다 |
| 쿠키 | 서버가 브라우저에 맡기는 작은 값. 브라우저는 같은 사이트에 요청할 때마다 자동으로 붙여 보낸다. 세션 번호표 `JSESSIONID`가 쿠키로 오간다 |
| CSRF 토큰 | 쓰기 요청마다 헤더에 넣어야 하는 값. 쿠키와 달리 브라우저가 자동으로 붙이지 않고, 다른 사이트의 스크립트는 이 값을 읽을 수 없다. 그래서 토큰이 맞으면 "MES 화면이 직접 보낸 요청"으로 볼 수 있다 |
| 401 · 403 | 401은 "누군지 모르겠다(로그인 필요)", 403은 "누군지는 알지만(또는 상관없이) 이 요청은 허용하지 않는다"이다. Dumm2에서 CSRF 토큰이 없거나 틀려도 403이다 |

## Dumm2에서 보기

### 누가 무엇을 할 수 있나: SecurityConfig

```java
.authorizeHttpRequests(auth -> auth
        .requestMatchers("/", "/index.html", "/assets/**", "/api/session", "/api/csrf", "/error")
        .permitAll()
        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/prometheus", "/livez", "/readyz")
        .permitAll()
        .requestMatchers(HttpMethod.GET, "/board/**", "/mes/**", "/erp/**").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/board/**", "/api/mes/**").permitAll()
        ...
        .anyRequest().authenticated())
```

위에서부터 처음 맞는 규칙이 적용된다.

| 요청 | 규칙 | 이유 |
|---|---|---|
| 화면 파일, `/api/session`, `/api/csrf` | 누구나 | 로그인 화면과 토큰을 받으려면 로그인 전에도 열려 있어야 한다 |
| 헬스·메트릭·프로브 | 누구나 (GET만) | Prometheus와 Kubernetes가 로그인 없이 확인한다. 대신 바깥 노출은 Nginx와 포트에서 막는다(아래) |
| 게시판·MES **조회** API | 누구나 (GET만) | 현장 화면은 로그인 없이 조회한다. 이 결정의 위험은 확인 질문 3에서 다룬다 |
| 그 밖의 모든 요청 | 로그인 필요 | 실적 등록, ERP 오더 접수, 재전송, 글쓰기 같은 쓰기 요청과 `/api/erp/**` |

나머지 설정은 화면이 React(SPA)라서 들어간 것이다.

```java
.formLogin(login -> login
        .loginProcessingUrl("/api/login")
        .successHandler((req, res, auth) -> res.setStatus(204))
        .failureHandler((req, res, ex) -> res.setStatus(401)))
.exceptionHandling(errors -> errors.authenticationEntryPoint(
        (req, res, ex) -> res.sendError(401)))
```

Spring Security는 원래 로그인에 성공하거나 실패하면 다른 **페이지로 이동**시킨다. React 화면에는 이동이 필요 없고 결과만 알면 되므로, 성공은 `204`, 실패와 로그인 필요는 `401`만 돌려준다.

CSRF 설정은 코드에 따로 없다. **Spring Security는 기본으로 CSRF 검사를 켠다.** GET·HEAD가 아닌 요청은 `X-CSRF-TOKEN` 헤더의 토큰을 세션의 토큰과 비교한다. 토큰은 [SessionController](../../backend/src/main/java/dev/moon5/dumm2/auth/SessionController.java)의 `GET /api/csrf`가 준다.

### 데모 계정과 비밀번호 저장

```java
InMemoryUserDetailsManager demoUser(@Value("${dumm2.demo-password}") String password, PasswordEncoder encoder) {
    var users = new InMemoryUserDetailsManager();
    if (!password.isBlank()) {
        users.createUser(User.withUsername("demo").password(encoder.encode(password)).roles("USER").build());
    }
    return users;
}
```

- 비밀번호는 BCrypt로 바꿔(해시) 메모리에 둔다. 원래 비밀번호를 그대로 들고 있지 않는다.
- 데모 비밀번호가 비어 있으면 계정 자체를 만들지 않는다. 화면 오른쪽 위의 **읽기 전용**이 이 상태다.

### 업무 수준의 인가

로그인만으로 다 되는 것은 아니다. 게시글 수정·삭제는 [PostService](../../backend/src/main/java/dev/moon5/dumm2/board/PostService.java)의 `findOwnedPost`가 작성자인지 확인하고, 아니면 `403`을 돌려준다. URL 규칙(`SecurityConfig`)은 "로그인했는가"까지만 보고, "이 데이터의 주인인가"는 업무 코드가 본다.

### 화면이 토큰을 붙이는 곳

[api.ts](../../frontend/src/api.ts)의 `write`는 쓰기 요청 직전에 토큰을 받아 헤더에 붙인다.

```ts
export async function write(path: string, options: RequestInit): Promise<Response> {
  const csrf = await api<CsrfToken>('/api/csrf');
  const headers = new Headers(options.headers);
  headers.set(csrf.headerName, csrf.token);
  return request(path, { ...options, headers });
}
```

요청마다 새로 받는 이유가 있다. 로그인하면 Spring Security가 **세션과 토큰을 새로 바꾼다.** 로그인 전에 받은 토큰을 계속 쓰면 403이 난다(아래 실습 8번).

### 비밀번호가 지나가는 길

| 단계 | 어디에 | 지키는 장치 |
|---|---|---|
| 만들기 | 저장소 루트 `.env` | [`.gitignore`](../../.gitignore)가 `.env`를 제외한다. 생성 명령은 `umask 077`로 나만 읽게 만든다 |
| 이미지 | 들어가지 않음 | [`.dockerignore`](../../.dockerignore)가 `.env`를 빌드 재료에서 뺀다 |
| Compose | 컨테이너 안 파일 `/run/secrets/…` | 환경변수가 아니라 파일로 넣는다. [Compose 기초](02-compose.md#비밀번호를-넘기는-방법) |
| Kubernetes | Secret → 파일 | `up.sh`가 무작위 값으로 만든다. Secret은 base64로 **인코딩**됐을 뿐 암호화가 아니므로 읽을 권한을 줄인다 |
| CI | 실행마다 무작위 생성 | [CI](../../.github/workflows/ci.yml)는 먼저 gitleaks로 Git 이력 전체에서 비밀값을 찾는다 |

### 바깥에 열지 않는 것

- 모든 포트가 `127.0.0.1:`로 열려 있어 같은 네트워크의 다른 PC는 접속할 수 없다.
- 메트릭(`/actuator/prometheus`)은 앱의 별도 포트 9091에서 나오고, Nginx는 `/actuator/`와 `/livez`·`/readyz`를 `404`로 막는다. 브라우저 쪽 8080으로는 내부 상태를 볼 수 없다.

## 직접 해보기

Compose 스택이 떠 있어야 한다([Compose 기초](02-compose.md)). 아래는 bash 기준이며, 데모 비밀번호를 화면에 출력하지 않고 `.env`에서 읽는다. 쿠키는 `cookies.txt` 파일에 저장된다.

```bash
set -a; . ./.env; set +a
B=http://127.0.0.1:8080; J=cookies.txt; O=00000000-0000-0000-0000-000000000000

curl -s -c $J -b $J $B/api/session                                                        # 1
curl -s -o /dev/null -w '%{http_code}\n' -c $J -b $J -X POST $B/api/mes/work-orders/$O/erp-retry   # 2
T=$(curl -s -c $J -b $J $B/api/csrf | jq -r .token)                                        # 3
curl -s -o /dev/null -w '%{http_code}\n' -c $J -b $J -X POST -H "X-CSRF-TOKEN: $T" $B/api/mes/work-orders/$O/erp-retry   # 4
curl -s -D - -o /dev/null -c $J -b $J -H "X-CSRF-TOKEN: $T" \
  --data-urlencode username=demo --data-urlencode "password=$DUMM2_DEMO_PASSWORD" $B/api/login   # 5
curl -s -c $J -b $J $B/api/session                                                        # 6
curl -s -o /dev/null -w '%{http_code}\n' -c $J -b $J -X POST -H "X-CSRF-TOKEN: $T" $B/api/mes/work-orders/$O/erp-retry   # 7
T=$(curl -s -c $J -b $J $B/api/csrf | jq -r .token)
curl -s -c $J -b $J -X POST -H "X-CSRF-TOKEN: $T" $B/api/mes/work-orders/$O/erp-retry       # 8
curl -s -o /dev/null -w '%{http_code}\n' $B/actuator/prometheus                           # 9
```

| 번호 | 결과 | 뜻 |
|---|---|---|
| 1 | `{"username":null,"loginEnabled":true}` | 아직 로그인하지 않았다. 데모 계정은 있다 |
| 2 | `403` | 토큰 없는 쓰기 요청. 로그인 여부를 보기 전에 CSRF 검사에서 막힌다 |
| 4 | `401` | 토큰은 맞지만 로그인하지 않았다 |
| 5 | `HTTP/1.1 204`와 `Set-Cookie: JSESSIONID=…; Path=/; HttpOnly` | 로그인 성공. 새 세션 번호표를 받았다. `HttpOnly`라서 화면의 JavaScript도 이 쿠키를 읽을 수 없다 |
| 6 | `{"username":"demo",...}` | 쿠키로 로그인 상태가 이어진다 |
| 7 | `403` | 로그인 **전에** 받은 토큰이다. 로그인하며 토큰이 바뀌었다 |
| 8 | `409`와 `"실패 상태인 전송만 재처리할 수 있습니다."` | 보안 검사를 모두 통과해 업무 코드까지 갔다. 없는 작업지시라 업무 규칙에서 거절됐다 |
| 9 | `404` | Nginx가 메트릭 경로를 막는다 |

실습이 끝나면 `cookies.txt`를 지운다. 브라우저에서도 확인해 본다. 개발자 도구(F12)의 **Application → Cookies**에서 `JSESSIONID`와 HttpOnly 표시를 보고, **Network**에서 실적 등록 요청의 `X-CSRF-TOKEN` 헤더를 찾는다.

## 자주 막히는 곳

- **로그인했는데 쓰기 요청이 403이다.** 로그인 전에 받은 CSRF 토큰을 쓰고 있다. 토큰을 다시 받는다.
- **401과 403이 헷갈린다.** 401이면 로그인 문제, 403이면 토큰이나 권한 문제다. Dumm2에서는 토큰이 없으면 로그인 여부와 상관없이 먼저 403이 난다.
- **화면에 "읽기 전용"이 뜬다.** 앱이 데모 비밀번호 없이 실행됐다. `.env`의 `DUMM2_DEMO_PASSWORD`를 확인한다.
- **앱을 다시 띄웠더니 로그아웃됐다.** 세션이 앱 메모리에 있기 때문이다. [알려진 제약](../system.md#알려진-제약)과 [로드맵 R-03](../roadmap.md#운영-개선)에 있다.
- **쿠키에 `Secure`가 없다.** `Secure` 쿠키는 HTTPS에서만 전송된다. 로컬 실습은 HTTP라서 붙이지 않았다. 실제 서비스는 HTTPS를 쓰고 `Secure`를 붙인다.

## 실제 회사라면

- 로그인과 권한은 사내 인증 시스템(OIDC 등)에 맡긴다. Dumm2에서는 mora 연동으로 다룬다([로드맵 P-09](../roadmap.md#기능-확장)).
- ERP 같은 **시스템**이 보내는 요청은 사람의 세션이 아니라 시스템 자격증명으로 인증한다. [ERP 오더 수업](../lessons/07-erp-order-intake.md#무엇을-언제-쓰나)
- 모든 통신은 HTTPS이고, 비밀값은 Vault 같은 비밀 저장소나 클라우드 KMS에서 꺼내 쓴다.

## 확인 질문

**1.** 작업자가 MES에 로그인한 채 다른 탭에서 악성 페이지를 열었다. 그 페이지가 숨긴 폼으로 `POST /api/mes/work-orders/{id}/erp-retry`를 보냈다. 쿠키는 붙어 갔는데 왜 실행되지 않을까?

<details>
<summary>풀이</summary>

쓰기 요청에는 `X-CSRF-TOKEN` 헤더가 있어야 한다. 악성 페이지는 MES의 `/api/csrf` 응답을 읽을 수 없다. 브라우저의 동일 출처 정책이 다른 사이트의 응답을 스크립트에 보여 주지 않기 때문이다. 폼은 원하는 헤더를 붙일 수도 없다. 그래서 요청은 CSRF 검사에서 403으로 끝난다.

</details>

**2.** 로그인 API가 다른 페이지로 이동시키지 않고 `204`만 돌려주는 이유는?

<details>
<summary>풀이</summary>

화면이 React라서 페이지 이동은 화면이 직접 결정한다. 서버는 성공(`204`)인지 실패(`401`)인지만 알려 주면 된다. `SessionMenu`는 성공하면 `/api/session`을 다시 불러 사용자 이름을 표시한다.

</details>

**3.** MES 조회 API는 로그인 없이 열려 있다. 어떤 위험이 있고, 지금은 무엇이 그 위험을 줄이고 있나?

<details>
<summary>풀이</summary>

8080에 닿을 수 있는 사람은 누구나 작업지시, 실적, 관리계획서를 읽을 수 있다. 지금은 모든 포트를 `127.0.0.1`에만 열어 내 PC 밖에서는 닿지 못하게 막고 있다. 앱을 터널이나 프록시로 공유하는 순간 이 보호가 사라진다. 실제 회사라면 조회에도 인증을 요구하고 공장별 권한을 확인한다([로드맵 P-09](../roadmap.md#기능-확장)).

</details>

이전: [React 기초](03-react.md) · 다음: [Kubernetes 기초](05-kubernetes.md)
