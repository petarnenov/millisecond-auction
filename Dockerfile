FROM eclipse-temurin:25.0.5.1_2-jdk AS build
WORKDIR /workspace
COPY . .
RUN ./gradlew --no-daemon :api:installDist :bot-runner:installDist

# The API and the runner share one user number: both open the sockets of the runner.
FROM eclipse-temurin:25.0.5.1_2-jre-alpine AS bot-runner
COPY --from=build /workspace/bot-runner/build/install/bot-runner/lib /opt/bot-runner/lib
# A new socket volume takes over the owner of this directory. The user needs a home: without one the
# script engine cannot unpack its library and falls back to the slow interpreter.
RUN addgroup -g 10001 runner && adduser -D -u 10001 -G runner runner \
    && mkdir -p /run/bot-runner && chown 10001:10001 /run/bot-runner
USER 10001:10001
# Socket files of an earlier run would stop the runner from opening its sockets. exec makes java
# process 1, which receives the signals of the container.
ENTRYPOINT ["/bin/sh", "-c", "rm -f /run/bot-runner/calls.sock /run/bot-runner/lease.sock && exec java --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow -XX:+UseG1GC -Xmx768m -cp '/opt/bot-runner/lib/*' io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication /run/bot-runner/calls.sock /run/bot-runner/lease.sock"]

FROM eclipse-temurin:25.0.5.1_2-jre-alpine AS api
COPY --from=build /workspace/api/build/install/api/lib /opt/api/lib
# A new socket volume takes over the owner of its directory.
RUN mkdir -p /run/bot-runners/matches /run/bot-runners/validations \
    && chown 10001:10001 /run/bot-runners/matches /run/bot-runners/validations
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-cp", "/opt/api/lib/*", "io.github.petarnenov.millisecondauction.api.Application"]
