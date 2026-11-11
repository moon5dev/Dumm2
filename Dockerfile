FROM node:24-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM nginx:1.30.6-alpine AS nginx
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1 \
    NGINX_ENVSUBST_FILTER="^(NGINX_LOCAL_RESOLVERS|DUMM2_NGINX_APP_HOST|DUMM2_NGINX_ERP_HOST)$" \
    DUMM2_NGINX_APP_HOST=app \
    DUMM2_NGINX_ERP_HOST=erp-sender
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=frontend /app/frontend/dist/ /usr/share/nginx/html/

FROM node:24-alpine AS erp-sender
WORKDIR /app
COPY integration/erp-sender/server.mjs ./
USER node
CMD ["node", "server.mjs"]

FROM eclipse-temurin:17-jdk AS backend
WORKDIR /app/backend
COPY backend/ ./
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar

FROM eclipse-temurin:17-jre AS app
WORKDIR /app
RUN mkdir /app/data && chown 10001:10001 /app/data
COPY --from=backend /app/backend/build/libs/dumm2-1.0.0.jar app.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "app.jar"]
