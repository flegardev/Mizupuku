# Docker

Build the debug APK and run JVM tests in a Linux x86-64 container. The build accepts Android SDK licenses while installing the SDK:

```sh
docker build --platform linux/amd64 --target artifact --output type=local,dest=./docker-artifacts .
```

The APK uses a disposable debug certificate. Android Studio or an Android device is needed to run it. Follow the existing release instructions for Play signing.
