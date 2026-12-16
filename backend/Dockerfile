# 1단계: 소스에서 실행 가능한 jar를 만든다.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts ./
# 기존 Windows 체크아웃에는 .gitattributes 적용 전의 CRLF가 남을 수 있다.
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
COPY gradle gradle
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon dependencies > /dev/null
COPY src src
# 테스트는 Testcontainers가 Docker를 써야 해서 이미지 빌드 안에서는 돌리지 않는다. 테스트는 CI(0-3)와 로컬에서 돈다.
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar -x test

# 2단계: JRE만 있는 작은 이미지에서 jar를 실행한다.
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /workspace/build/libs/dumm2-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
