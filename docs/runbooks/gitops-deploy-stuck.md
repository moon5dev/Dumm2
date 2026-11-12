# 배포가 Synced·Healthy가 되지 않는다 (GitOps)

> GitOps 실습 환경(`deploy/gitops`)의 런북이다. 개념은 [GitOps 수업](../lessons/10-gitops-delivery.md)에 있다. `kubectl`이 낯설면 [Kubernetes 기초](../basics/05-kubernetes.md)를 먼저 본다.

## 증상

다음 중 하나다. **경보는 아직 없다.** 배포한 사람이 직접 확인한다.

- `deploy/gitops/release.sh`가 `10분 안에 Synced·Healthy가 되지 않았습니다`로 끝났다.
- Argo CD 화면이나 `k -n argocd get application dumm2`에서 `OutOfSync`, `Progressing`, `Degraded`, `Unknown`이 보인다.

## 영향

`maxUnavailable: 0`이라 새 Pod가 준비되지 않으면 기존 Pod가 계속 요청을 받는다. 그래서 대부분은 **새 버전이 안 나갔을 뿐 MES는 정상**이다. 먼저 이것부터 확인한다. 기존 Pod까지 없거나 준비되지 않았다면 [MES 메트릭 수집 중단 런북](dumm2-scrape-down.md)으로 간다.

Argo CD는 요청 경로에 있지 않다. Argo CD가 멈춰도 MES는 계속 돌고, 새 배포와 drift 복구만 멈춘다.

## 먼저 확인 (5분)

저장소 루트에서 함수를 등록한다.

```bash
k() { kubectl --kubeconfig .env.cd/kubeconfig --context kind-dumm2-cd "$@"; }
```

1. MES가 응답하는지 본다. 기존 Pod가 `1/1 Running`이면 서두르지 않는다.

   ```bash
   k -n dumm2 get pods -l app=dumm2-app
   ```

2. Argo CD가 **어느 커밋**을 보고 있는지 설정 저장소와 맞춰 본다.

   ```bash
   k -n argocd get application dumm2 -o json | jq '{revision: .status.sync.revision[0:7], sync: .status.sync.status, health: .status.health.status, conditions: [.status.conditions[]?.message]}'
   git -C .env.cd/deploy-repo log --oneline -3
   ```

   `Synced`·`Healthy`라도 `revision`이 방금 push한 커밋이 아니면 아직 새 커밋을 읽지 않은 것이다. Argo CD는 30초마다 저장소를 확인한다.

3. 어느 리소스가 문제인지 본다. Argo CD 화면에서는 리소스 나무에서 색이 다른 카드다. Argo CD v3는 리소스별 Health를 Application 상태에 저장하지 않으므로, 명령으로는 Kubernetes 리소스를 직접 본다.

   ```bash
   k -n dumm2 get pods
   k -n dumm2 get deployment app -o json | jq -c '.status.conditions[] | {type, status, reason}'
   ```

   같은 앱의 Pod가 두 개이고 하나만 `Running`이면 새 버전이 뜨지 못한 것이다. `k -n dumm2 get deployments`는 기존 Pod가 살아 있으면 `1/1`로 정상처럼 보이므로 이것만 보고 판단하지 않는다. 조건의 `Progressing`이 `False`·`ProgressDeadlineExceeded`이면 배포 기한(4분)을 넘겼다.

## 원인별 조치

| 확인 결과 | 뜻 | 조치 |
|---|---|---|
| `Synced` · `Progressing`, 새 Pod가 `ErrImagePull`·`ImagePullBackOff` | Git대로 적용했지만 이미지를 받지 못한다. 태그 오타이거나 레지스트리에 올리지 않았다 | `curl -s http://127.0.0.1:5001/v2/dumm2-app/tags/list`로 태그가 있는지 본다. 없으면 설정 저장소에서 `git revert --no-edit HEAD` 뒤 push한다. [잘못된 태그 실습](../lessons/10-gitops-delivery.md#3-잘못된-태그를-배포하고-git-revert로-되돌리기) |
| `Synced` · `Degraded`, Deployment 조건이 `Progressing=False`·`ProgressDeadlineExceeded` | 위 상태가 4분(`progressDeadlineSeconds: 240`) 넘게 이어졌다 | 같다. 기존 Pod는 계속 요청을 받는다. |
| `Synced` · `Progressing`, 새 Pod가 `CrashLoopBackOff`이거나 `0/1 Running`에서 멈춤 | 이미지는 받았지만 앱이 뜨지 못한다 | `k -n dumm2 logs <새 Pod 이름> --previous`로 오류를 본다. `.log.level == "ERROR"` 줄을 찾는다. 원인을 알 때까지 설정 저장소를 revert해 둔다. |
| `OutOfSync`가 계속된다 | Git대로 적용하지 못한다. 매니페스트 오류나 권한 문제다 | `conditions`와 `k -n argocd get application dumm2 -o json \| jq .status.operationState.message`를 본다. 잘못된 커밋이면 revert한다. |
| Sync가 `Unknown`이고 조건이 `ComparisonError`, 메시지에 `failed to list refs`와 `dumm2-git` | Argo CD가 설정 저장소를 읽지 못한다. Health는 `Healthy`로 남고 MES는 정상이다 | `docker ps -a --filter name=dumm2-git`로 Git 서버가 떠 있는지 본다. 멈춰 있으면 `docker start dumm2-git`. 30초 안에 `Synced`로 돌아온다. |
| `kubectl`로 고쳤는데 몇 초 뒤 원래대로 돌아간다 | `selfHeal`이 Git의 상태로 되돌린 것이다. 정상 동작이다 | 고칠 것은 설정 저장소에 커밋한다. |

**하지 않는 것:** `kubectl rollout undo`나 `kubectl set image`로 되돌리지 않는다. Git에는 여전히 잘못된 상태가 있으므로 Argo CD가 곧 다시 바꾼다.

## 복구 확인

```bash
k -n argocd get application dumm2
k -n dumm2 get pods -l app=dumm2-app
```

`Synced`·`Healthy`이고, `revision`이 되돌린 커밋이며, 앱 Pod가 하나만 `1/1 Running`이면 끝이다. 화면에서 작업지시 상세가 열리는지도 본다.

## 기록

잘못된 커밋과 revert 커밋의 해시, 기존 Pod가 계속 응답했는지, 발견까지 걸린 시간을 [장애 기록](../incidents/README.md)에 남긴다. 배포 경보가 없어 늦게 알았다면 그 사실도 적는다.
