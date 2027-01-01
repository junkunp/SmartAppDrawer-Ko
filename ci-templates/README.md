# CI 워크플로 템플릿 (수동 복사용)

이 저장소에 연결된 Pickle GitHub App 토큰에는 `workflows` 권한이 없어 `.github/workflows/` 파일을 직접 푸시할 수 없습니다.
아래 파일 내용을 GitHub 웹 편집기로 복사해 넣으면 GitHub Actions가 바로 실행됩니다.

1. GitHub에서 이 저장소 → **Add file → Create new file**
2. 파일 이름: `.github/workflows/build-apk.yml`
3. 아래 원본 파일 내용을 모두 붙여넣고 **Commit changes**
   - https://raw.githubusercontent.com/junkunp/SmartAppDrawer-Ko/main/ci-templates/build-apk.yml
   - (선택) `.github/workflows/ci.yml` ← https://raw.githubusercontent.com/junkunp/SmartAppDrawer-Ko/main/ci-templates/ci.yml

`build-apk.yml`이 실행되면 규칙 검증 → CoreLogicTest → 서명 APK 빌드 → Artifact 업로드 → Releases(`v2.6.8-ko.1`) 게시까지 자동으로 진행됩니다.
