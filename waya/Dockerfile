# 빌드 단계 — gradle wrapper로 bootJar만 뽑아내고 이 레이어는 최종 이미지에 안 남는다.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
# gradlew 실행 권한은 git에서도 고쳐뒀지만(100755), zip 다운로드 등 다른 경로로 받을 경우까지
# 대비해 빌드 시점에 한 번 더 보정한다. -Xmx512m은 RAM이 작은 서버(1GB대)에서 OOM 없이
# 빌드되게 하는 안전장치.
RUN chmod +x gradlew \
 && ./gradlew bootJar --no-daemon -x test -Dorg.gradle.jvmargs=-Xmx512m

# 실행 단계 — JDK 대신 더 가벼운 JRE로, 빌드 산출물(jar) 하나만 담는다.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
