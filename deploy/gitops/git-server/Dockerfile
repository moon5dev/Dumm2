# 실습용 설정 저장소 서버. git의 smart HTTP를 nginx 뒤에서 제공한다.
# 실제 회사라면 GitHub Enterprise나 GitLab 같은 사내 Git 서버가 이 자리에 있다.
FROM nginx:1.30.6-alpine
RUN apk add --no-cache git git-daemon fcgiwrap spawn-fcgi
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY entrypoint.sh /usr/local/bin/dumm2-git-entrypoint
RUN chmod 0755 /usr/local/bin/dumm2-git-entrypoint
EXPOSE 80
ENTRYPOINT ["/usr/local/bin/dumm2-git-entrypoint"]
