FROM eclipse-temurin:25-jdk-jammy AS build
ARG ANDROID_TOOLS=16111833
ENV ANDROID_HOME=/opt/android-sdk
RUN apt-get update && apt-get install -y --no-install-recommends curl unzip && rm -rf /var/lib/apt/lists/*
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
    && ./gradlew --no-daemon --no-configuration-cache :app:testDebugUnitTest :app:assembleDebug

FROM scratch AS artifact
COPY --from=build /app/app/build/outputs/apk/debug/app-debug.apk /
