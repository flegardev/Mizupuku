FROM ubuntu:24.04 AS build
ARG ANDROID_TOOLS=16111833
ENV ANDROID_HOME=/opt/android-sdk JAVA_HOME=/opt/jbr
ENV PATH="/opt/jbr/bin:${PATH}"
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl fontconfig git unzip && rm -rf /var/lib/apt/lists/*
RUN curl --fail --location --silent --show-error \
    "https://cache-redirector.jetbrains.com/intellij-jbr/jbrsdk-25.0.4.1-linux-x64-b508.41.tar.gz" \
    --output /tmp/jbr.tar.gz \
    && echo "1a99b7ac222cfc21778a37709d511e266066bdf4e95e78e740fb07019bff0ff4049aecd91f8368a01b2f08a57c552c84540caebfe96871d75b2b79a62b109fda  /tmp/jbr.tar.gz" | sha512sum -c - \
    && mkdir -p "$JAVA_HOME" \
    && tar -xzf /tmp/jbr.tar.gz --strip-components=1 -C "$JAVA_HOME" \
    && rm /tmp/jbr.tar.gz
RUN curl --fail --location --silent --show-error \
    "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_TOOLS}_latest.zip" \
    --output /tmp/android-tools.zip \
    && echo "e025545c62a8e64c7559119566a569fb1dec5f60  /tmp/android-tools.zip" | sha1sum -c - \
    && unzip -q /tmp/android-tools.zip -d /tmp/android-tools \
    && mkdir -p "$ANDROID_HOME/cmdline-tools" \
    && mv /tmp/android-tools/cmdline-tools "$ANDROID_HOME/cmdline-tools/latest" \
    && rm -rf /tmp/android-tools /tmp/android-tools.zip
RUN yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null \
    && "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.0" "build-tools;36.1.0"
WORKDIR /app
COPY . .
RUN sed -i 's/\r$//' gradlew \
    && chmod +x gradlew \
    && keytool -genkeypair -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 3650 \
        -keystore debug.keystore -storepass android -keypass android -dname "CN=Android Debug" -noprompt \
    && ./gradlew --no-daemon --no-configuration-cache --max-workers=2 :app:testDebugUnitTest :app:assembleDebug

FROM scratch AS artifact
COPY --from=build /app/app/build/outputs/apk/debug/app-debug.apk /
