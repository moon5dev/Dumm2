# Docker: 이미지와 컨테이너

> 처음 보는 사람을 위한 기초 문서다. 다 읽고 나면 Dumm2의 [Dockerfile](../../Dockerfile)을 한 줄씩 설명하고, 앱 이미지를 컨테이너 하나로 띄웠다가 지울 수 있다. 모르는 용어는 [용어집](../glossary.md)에서 찾는다.

## 왜 필요한가

Dumm2를 돌리려면 JDK 17, Node.js, Nginx, PostgreSQL이 필요하다. 신입마다 PC에 이것들을 맞는 버전으로 깔게 하면 "제 PC에서는 안 돼요"가 반드시 나온다. 운영 서버에서도 똑같은 문제가 생긴다.

Docker는 프로그램과, 그 프로그램이 돌아가는 데 필요한 모든 것(JRE, 설정 파일, 라이브러리)을 하나의 **이미지**로 굳힌다. 이미지는 어느 PC, 어느 서버에서 실행해도 똑같이 동작한다. 공장으로 치면 설비를 현장마다 새로 조립하지 않고, 검증이 끝난 설비 세트를 통째로 들여오는 것과 같다.

## 핵심 개념

| 개념 | 한 줄 설명 | Dumm2 예 |
|---|---|---|
| 이미지 | 실행에 필요한 파일을 굳혀 둔 읽기 전용 꾸러미 | `dumm2-app:local` |
| 태그 | 이미지의 버전 이름. `이름:태그` 형식 | `local`, `lab-v1` |
| 컨테이너 | 이미지를 실행한 것. 멈추거나 지우면 안에서 바꾼 파일은 사라진다 | `dumm2-app-1` |
| Dockerfile | 이미지를 만드는 순서를 적은 파일. 각 줄이 층(레이어)이 되고, 바뀌지 않은 층은 다시 만들지 않는다(캐시) | [Dockerfile](../../Dockerfile) |
| 포트 매핑 | 컨테이너는 자기만의 네트워크를 가진다. 밖에서 들어오려면 "내 PC 포트 → 컨테이너 포트"를 연결해야 한다 | `127.0.0.1:8080->80` |

이미지와 컨테이너의 관계는 Java의 클래스와 객체와 비슷하다. 클래스 하나로 객체를 여러 개 만들 수 있듯이, 이미지 하나로 컨테이너를 여러 개 띄울 수 있다.

## Dumm2에서 보기: Dockerfile

Dumm2의 Dockerfile 하나에는 이미지 다섯 개를 만드는 단계가 들어 있다. 이렇게 단계를 나누는 것을 **멀티 스테이지 빌드**라고 한다. `FROM ... AS 이름`이 단계 하나의 시작이다.

| 단계 | 시작 이미지 | 하는 일 | 최종 이미지인가 |
|---|---|---|---|
| `frontend` | `node:24-alpine` | `npm ci`로 라이브러리를 받고 `npm run build`로 React 화면을 `dist/`에 만든다 | 아니오. 재료만 만든다 |
| `nginx` | `nginx:1.30.6-alpine` | Nginx 설정 템플릿과 `frontend` 단계의 `dist/`를 복사한다 | 예. 화면과 프록시 담당 |
| `erp-sender` | `node:24-alpine` | 모의 ERP 송신기 스크립트 하나를 복사한다 | 예 |
| `backend` | `eclipse-temurin:17-jdk` | Gradle로 Spring Boot JAR를 만든다 | 아니오. 재료만 만든다 |
| `app` | `eclipse-temurin:17-jre` | `backend` 단계의 JAR만 복사해 실행한다 | 예. MES 본체 |

몇 줄을 자세히 보자.

```dockerfile
FROM node:24-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build
```

- `WORKDIR`는 이후 명령이 실행될 폴더다.
- 라이브러리 목록(`package.json`)을 먼저 복사해 설치하고, 화면 코드는 그 다음에 복사한다. 화면 코드만 바꾸면 위의 설치 단계는 캐시를 그대로 쓰므로 빌드가 빨라진다.

```dockerfile
FROM eclipse-temurin:17-jre AS app
WORKDIR /app
RUN mkdir /app/data && chown 10001:10001 /app/data
COPY --from=backend /app/backend/build/libs/dumm2-1.0.0.jar app.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- `COPY --from=backend`는 앞 단계에서 만든 JAR만 가져온다. 그래서 최종 이미지에는 JDK, Gradle, 소스 코드가 없다. 이미지가 작아지고, 공격받을 수 있는 도구도 줄어든다.
- `USER 10001`은 root가 아닌 사용자로 실행하라는 뜻이다. 앱에 구멍이 생겨도 컨테이너 안에서 할 수 있는 일이 줄어든다.
- `ENTRYPOINT`는 컨테이너가 시작될 때 실행할 명령이다.

[`.dockerignore`](../../.dockerignore)는 이미지를 만들 때 **보내지 않을** 파일 목록이다. `.env`(비밀번호)와 `node_modules`, `build`가 들어 있다. 비밀번호가 이미지에 실수로 들어가지 않게 막고, 빌드 재료도 가볍게 한다.

## 직접 해보기

[Docker Desktop](https://docs.docker.com/desktop/)을 설치하고 실행한 뒤, 저장소 루트에서 따라 한다.

**1. 앱 이미지만 만든다.** `--target app`은 Dockerfile의 `app` 단계까지만 만들라는 뜻이다. 첫 빌드는 라이브러리를 받느라 몇 분 걸린다.

```bash
docker build --target app -t dumm2-app:try .
docker image ls dumm2-app
```

목록에 `dumm2-app  try`가 보이면 된다. 크기는 600MB 안팎이다.

**2. 컨테이너 하나로 띄운다.** 아직 PostgreSQL이 없으므로 앱은 컨테이너 안의 H2 파일 DB로 뜬다.

```bash
docker run -d --rm --name dumm2-try -p 127.0.0.1:8081:8080 -e SERVER_ADDRESS=0.0.0.0 dumm2-app:try
```

| 옵션 | 뜻 |
|---|---|
| `-d` | 터미널을 붙잡지 않고 뒤에서 실행한다 |
| `--rm` | 멈추면 컨테이너를 자동으로 지운다 |
| `--name dumm2-try` | 컨테이너 이름. 이후 명령에서 이 이름으로 부른다 |
| `-p 127.0.0.1:8081:8080` | 내 PC의 8081을 컨테이너의 8080에 연결한다. 내 PC 안에서만 접속할 수 있다 |
| `-e SERVER_ADDRESS=0.0.0.0` | 환경변수를 넣는다. 이유는 아래 "자주 막히는 곳"에 있다 |

몇 초 뒤 확인한다.

```bash
docker ps
curl http://127.0.0.1:8081/api/session
```

`docker ps`에 `dumm2-try`가 `Up`으로 보이고, curl은 `{"username":null,"loginEnabled":false}`를 돌려준다. 데모 비밀번호를 넣지 않았으니 읽기 전용이다. 브라우저에서 [127.0.0.1:8081/mes](http://127.0.0.1:8081/mes)도 열어 본다.

**3. 컨테이너 안을 들여다본다.**

```bash
docker logs --tail=5 dumm2-try      # 앱이 찍은 로그
docker exec dumm2-try id            # 안에서 명령 실행: uid=10001 이 보인다
docker exec dumm2-try ls /app/data  # H2 파일 dumm2.mv.db 가 보인다
```

**4. 멈춘다.**

```bash
docker stop dumm2-try
docker ps -a --filter name=dumm2-try
```

`--rm` 덕분에 컨테이너가 목록에서 사라졌다. 안에 있던 `/app/data/dumm2.mv.db`도 함께 사라졌다. 데이터를 남기는 방법은 [Compose 기초](02-compose.md)의 볼륨에서 다룬다.

## 자주 막히는 곳

- **`SERVER_ADDRESS` 없이 띄우면 접속이 안 된다.** Dumm2는 보안을 위해 기본으로 `127.0.0.1`에서만 요청을 받는다([설정](../../backend/src/main/resources/application.yaml)). 그런데 컨테이너 안의 `127.0.0.1`은 **컨테이너 자기 자신**이다. 포트 매핑으로 들어온 요청은 바깥에서 오므로 거절된다. 그래서 컨테이너에서는 `0.0.0.0`(모든 주소)으로 열고, 대신 포트 매핑에서 `127.0.0.1:`을 붙여 내 PC 밖으로는 열지 않는다. 실제로 이 옵션을 빼고 띄우면 curl이 응답을 받지 못한다.
- **`port is already allocated`.** 내 PC의 그 포트를 다른 프로그램이 쓰고 있다. `bootRun`이나 다른 컨테이너가 8080을 쓰고 있는지 확인하고 다른 포트(`-p 127.0.0.1:8082:8080`)를 쓴다.
- **종료 코드 143과 137.** `docker ps -a`의 `Exited (143)`은 정상 종료 신호(SIGTERM)를 받고 끝났다는 뜻이다. `Exited (137)`은 강제로 죽었다는 뜻이며, 메모리 부족일 때가 많다.
- **코드를 고쳤는데 그대로다.** 이미지는 빌드한 순간의 코드로 굳어 있다. 코드를 바꿨으면 이미지를 다시 빌드하고 컨테이너를 새로 띄워야 한다.

## 확인 질문

**1.** `docker run --rm`으로 띄운 앱에 로그인해서 글을 썼다. `docker stop` 후 같은 명령으로 다시 띄우면 글이 남아 있을까?

<details>
<summary>풀이</summary>

남아 있지 않다. H2 파일은 컨테이너 안 `/app/data`에 있었고, `--rm`으로 컨테이너가 지워지면서 같이 사라졌다. 남기려면 컨테이너 밖 저장소를 `/app/data`에 붙여야 한다. `-v dumm2-try-data:/app/data`처럼 볼륨을 붙이면 컨테이너를 지워도 파일이 남는다. [예전 H2 데이터 확인](../production-lab.md#예전-h2-데이터-확인)의 명령이 이 방식이다.

</details>

**2.** `app` 단계는 왜 `17-jdk`가 아니라 `17-jre` 이미지로 시작할까?

<details>
<summary>풀이</summary>

JDK는 컴파일러와 개발 도구를 포함하고, JRE는 실행에 필요한 것만 있다. 컴파일은 `backend` 단계에서 끝났으므로 최종 이미지에는 실행 환경만 있으면 된다. 이미지가 작아지고 내려받기와 배포가 빨라지며, 컨테이너 안에 남는 도구가 적어 보안에도 낫다.

</details>

**3.** 화면 코드 한 줄을 바꾸고 다시 빌드했다. `npm ci` 단계가 다시 실행될까?

<details>
<summary>풀이</summary>

실행되지 않는다. `npm ci` 층은 `package.json`과 `package-lock.json`만 보고 만든 층이다. 두 파일이 그대로면 캐시를 쓴다. 화면 코드는 그 뒤의 `COPY frontend/ ./`부터 다시 처리된다.

</details>

다음: [Compose 기초](02-compose.md)
