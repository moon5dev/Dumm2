#!/bin/sh
set -eu

# 설정 저장소가 없으면 빈 저장소를 만든다. 실습용이라 인증 없이 push를 받는다.
repo=/srv/git/dumm2-deploy.git
if [ ! -d "$repo" ]; then
  git init --quiet --bare --initial-branch=main "$repo"
  git -C "$repo" config http.receivepack true
fi
chown -R nginx:nginx /srv/git

HOME=/srv/git spawn-fcgi -s /run/fcgiwrap.sock -u nginx -g nginx -U nginx -G nginx -- /usr/bin/fcgiwrap
exec nginx -g 'daemon off;'
