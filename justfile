gradle := env("GRADLE", "./gradlew")

test:
    "{{gradle}}" :app:testDebugUnitTest

build:
    "{{gradle}}" :app:assembleRelease
    mkdir -p release
    cp app/build/outputs/apk/release/app-release.apk "release/CPF-$(cat VERSION)-arm64-v8a.apk"

release $version:
    python3 scripts/release.py "$version"
