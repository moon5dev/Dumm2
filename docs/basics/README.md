# 기초 문서

Dumm2는 Docker, Compose, Kubernetes, React, Spring Security 위에서 돌아간다. 이 기술을 처음 보는 신입이 런북과 수업 문서를 따라갈 수 있도록, 각 기술을 Dumm2의 실제 파일로 처음부터 설명한다. Java, SQL, HTTP 기초는 안다고 가정한다.

| 순서 | 문서 | 다 읽으면 할 수 있는 것 | 걸리는 시간(예상) |
|---|---|---|---|
| 1 | [Docker: 이미지와 컨테이너](01-docker.md) | Dockerfile을 한 줄씩 설명하고, 앱 이미지를 컨테이너 하나로 띄웠다 지운다 | 반나절 |
| 2 | [Docker Compose: 여러 컨테이너를 한 번에](02-compose.md) | `compose.yaml`을 읽고, 스택을 띄워 로그·DB를 보고, 데이터를 지우지 않고 내린다 | 반나절 |
| 3 | [React: 화면을 컴포넌트로 만들기](03-react.md) | 작업지시 상세 화면이 데이터를 가져와 다시 그리는 흐름을 설명하고, 화면을 고쳐 바로 확인한다 | 하루 |
| 4 | [웹 보안 설정: 로그인, 세션, CSRF, 비밀값](04-web-security.md) | 어떤 요청이 열리고 막히는지 설명하고, 401과 403을 curl로 재현한다 | 반나절 |
| 5 | [Kubernetes: 원하는 상태를 선언하면 유지해 준다](05-kubernetes.md) | `deploy/k8s`를 Compose와 짝짓고, 연습 클러스터에서 Pod를 지워 되살아나는 것을 본다 | 하루 |

순서대로 읽는 것이 좋다. 3·4번은 Compose 스택이 떠 있다고 가정하고, 5번은 1·2번의 개념을 그대로 이어 쓴다. 모르는 용어는 [용어집](../glossary.md)에서 찾는다.

## 준비물

| 도구 | 언제 필요한가 | 설치 |
|---|---|---|
| Git | 처음부터 | [git-scm.com](https://git-scm.com/downloads) |
| Docker Desktop | 1·2·4·5번 | [docs.docker.com/desktop](https://docs.docker.com/desktop/) |
| jq | 로그와 JSON 응답을 읽을 때 | macOS `brew install jq`, 그 밖은 [jq](https://github.com/jqlang/jq) |
| Node.js 22.13 이상 | 3번에서 화면을 직접 고칠 때, [코드 규칙 검사](../../README.md#코드-규칙-검사)를 돌릴 때 | [nodejs.org](https://nodejs.org/) |
| kind, kubectl | 5번 | macOS `brew install kind kubectl`, 그 밖은 [kind](https://kind.sigs.k8s.io/docs/user/quick-start/#installation) · [kubectl](https://kubernetes.io/docs/tasks/tools/) |
| JDK 17 | Docker 없이 백엔드를 직접 실행하거나 Java 정렬·검사를 돌릴 때 | [README의 실행](../../README.md#실행) |

Windows에서는 명령을 Git Bash나 WSL에서 실행한다.
