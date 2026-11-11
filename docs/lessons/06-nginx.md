# Nginx에서 React 파일과 API 요청 나누기

> Docker와 Compose가 처음이라면 [Docker 기초](../basics/01-docker.md)와 [Compose 기초](../basics/02-compose.md)부터 읽는다.

브라우저에서 Dumm2의 첫 화면은 열리는데 작업지시 목록 요청이 502나 504를 반환한다. 화면 파일은 Nginx에 있고 목록은 Spring Boot에서 조회한다. 두 요청을 각각 따라가면 어느 서비스에서 문제가 생겼는지 확인할 수 있다.

## 먼저 지킬 규칙

- 브라우저는 `http://127.0.0.1:8080`에서 화면과 API에 접근한다. 같은 주소에서 로그인 쿠키와 CSRF 요청을 주고받는다.
- Nginx는 React의 HTML과 JS·CSS 파일을 제공한다. `/api/erp/production-orders`는 ERP 송신기에, 나머지 `/api/` 요청은 Spring에 전달한다.
- 여러 첨부파일을 한 번에 보낼 수 있게 프록시의 요청 크기 제한과 Spring의 멀티파트 제한을 맞춘다.
- Spring 컨테이너를 다시 만들면 Nginx가 Docker DNS에서 `app`의 주소를 다시 확인한다.

## 무엇을 언제 쓰나

`8080 → nginx:80 → app:8080`으로 연결한다. 이 구성에서는 화면과 API의 이미지를 각각 빌드해 배포할 수 있다. 그만큼 두 이미지가 기대하는 API 형식을 맞춰야 하고, 요청이 실패하면 Nginx와 Spring 양쪽의 상태를 확인한다.

브라우저가 `/mes/orders/…`를 열면 Nginx가 해당 주소의 요청을 받는다. 화면 경로에 일치하는 파일이 없으면 `try_files`가 `index.html`을 제공한다. HTML과 JS를 받은 뒤 React Router가 주소를 읽고 상세 API를 호출한다. `/api/` 위치의 `proxy_pass`는 upstream 주소까지만 지정한다. Spring 컨트롤러가 사용하는 `/api/mes/…` 경로를 그대로 받게 하기 위해서다. [Nginx try_files](https://nginx.org/en/docs/http/ngx_http_core_module.html#try_files) · [Nginx proxy_pass](https://nginx.org/en/docs/http/ngx_http_proxy_module.html#proxy_pass)

첨부는 파일당 5MB, 최대 5개다. Nginx의 `client_max_body_size 26m`는 파일 내용과 폼 메타데이터를 합한 요청 전체에 적용되고, Spring이 각 파일과 요청 크기를 검사한다. 요청 한도가 맞지 않으면 Spring에 도달하기 전에 Nginx가 413을 반환할 수 있다. [Nginx 요청 크기 제한](https://nginx.org/en/docs/http/ngx_http_core_module.html#client_max_body_size)

생산오더 경로의 `location = /api/erp/production-orders`는 해당 경로에 정확히 일치한다. 본문 한도는 4KB이고, 프록시는 `erp-sender`로 전달한다. 송신기가 같은 경로의 Spring 수신 API를 호출한다. [Nginx location](https://nginx.org/en/docs/http/ngx_http_core_module.html#location) · [ERP 주문 접수 수업](07-erp-order-intake.md)

## 코드 따라 읽기

1. `Dockerfile`의 `nginx` 단계는 React 빌드 결과를 복사하고, `app` 단계는 Spring JAR를 실행한다. Compose에서 호스트 8080이 어느 서비스에 연결되는지 확인한다. [Dockerfile](../../Dockerfile) · [Compose 설정](../../compose.yaml)
2. Nginx의 `/assets/`는 파일명에 해시가 붙은 JS·CSS를 캐시하고, 첫 HTML은 다음 방문에 재검증한다. 같은 파일의 URL과 내용이 같이 바뀌는 이유를 빌드 결과에서 확인한다. [Nginx 설정](../../nginx/default.conf.template)
3. Nginx 이미지가 시작할 때 컨테이너의 DNS와 환경변수를 설정에 채운다. Compose에서는 `server app:8080 resolve`가 Docker 내장 DNS에서 `app` 주소를 다시 조회한다. `proxy_connect_timeout 3s`로 연결 대기 시간을 제한한다. Spring이 시작하는 동안에는 API가 잠시 502나 504를 반환할 수 있다. [Nginx upstream resolve](https://nginx.org/en/docs/http/ngx_http_upstream_module.html#resolve) · [Docker 내장 DNS](https://docs.docker.com/engine/network/#dns-services) · [Kubernetes 실습](08-kubernetes-delivery.md)

## 직접 재현하기

저장소 루트에서 Compose를 실행한 뒤, HTML과 API가 각각 응답하는지 본다. 기존 환경은 로컬 `.env`와 PostgreSQL 볼륨을 사용해 이어서 실행한다.

```bash
docker compose up --build -d
docker compose port nginx 80
curl -I http://127.0.0.1:8080/
curl -I http://127.0.0.1:8080/mes/orders
curl -fsS http://127.0.0.1:8080/api/session
```

1. 8080에서 `demo`로 로그인하고, 게시판에 1MB보다 큰 파일을 첨부한다. 글 상세에서 파일을 받아 원본과 비교한다.
2. `docker compose stop app`을 실행하고 같은 두 HTTP 요청을 반복한다. HTML은 200으로 열리고 API는 502나 504를 반환한다.
3. `docker compose up -d --no-deps --force-recreate app`으로 Spring을 다시 띄운다. API가 응답할 때까지 확인하고, 같은 게시글에서 첨부를 다시 받아본다.

`docker compose logs --tail=30 nginx app`으로 상태 변화를 확인한다. Grafana의 HTTP 메트릭은 Spring에 도달한 요청을 집계하므로, Nginx가 반환한 502·504는 Nginx 접근 로그에서 찾는다.

## 먼저 답해보기

브라우저에서 `/api/mes/work-orders/page`를 요청했을 때 Spring 쪽 로그에 요청이 보이지 않고 Nginx가 502를 반환한다. 어떤 서비스의 어떤 주소를 확인해야 할까?

<details>
<summary>풀이</summary>

Nginx는 브라우저의 요청을 받았다. `docker compose ps -a nginx app postgres`에서 Spring의 상태를 확인하고, Nginx 로그에서 내부 `app:8080` 연결 결과를 본다. Spring이 기동에 실패했다면 앱 로그에서 DB 접속과 시작 오류를 확인한다.

</details>
