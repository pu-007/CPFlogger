gradle := env("GRADLE", "./gradlew")

test:
    "{{gradle}}" :app:testDebugUnitTest

build:
    "{{gradle}}" :app:assembleRelease
    mkdir -p release
    cp app/build/outputs/apk/release/app-release.apk "release/CPF-$(cat VERSION)-arm64-v8a.apk"

release $version *flags:
    python3 scripts/release.py "$version" {{flags}}

release-github $version:
    python3 scripts/release.py "$version" --github
