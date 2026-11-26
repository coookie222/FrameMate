# GitHub 협업 규칙

4명 Android·Kotlin 팀 프로젝트의 기본 작업 흐름입니다. `main`은 항상 실행 가능한 상태로 유지하고, 직접 커밋하지 않습니다. 모든 변경은 작업 브랜치에서 PR로 올립니다.

## 브랜치

이슈 하나당 브랜치 하나를 만듭니다. 설명은 영어 소문자와 하이픈으로 쓰고, 브랜치 이름은 아래 형식을 사용합니다.

```text
종류/이슈번호-짧은-영어-설명
```

종류는 `feat`(기능), `fix`(버그), `refactor`(동작을 유지하는 구조 정리), `chore`(설정·빌드·의존성), `docs`(문서), `design`(UI·리소스만)입니다.

예: `feat/12-login-screen`, `fix/18-crash-on-rotate`, `chore/6-github-conventions`

## 커밋과 PR

커밋 메시지는 `[#이슈번호] 종류: 한 일` 형식으로 작성합니다.

```text
[#12] feat: 로그인 화면 입력칸과 버튼 배치
```

PR은 `main`을 대상으로 열고, 본문에 `Closes #이슈번호`를 적습니다. 팀원 한 명이 리뷰하고 Android 빌드·검사 결과를 확인한 뒤 **Squash and merge**로 합칩니다. 머지 후 작업 브랜치는 삭제합니다. PR 제목도 커밋 메시지 형식으로 작성하면 스쿼시 커밋을 정리하기 쉽습니다.

## 충돌 해결

작업 브랜치에서 변경 내용을 커밋한 다음 `main`을 병합합니다.

```bash
git fetch origin
git switch feat/12-login-screen
git merge origin/main
# 충돌 파일을 열어 수정한 뒤
git add <해결한-파일>
git commit
git push
```

PR로 돌아가 검사와 리뷰를 다시 확인합니다.

## 팀원 안내문

> 작업 전에 이슈를 만들고 `feat/12-login-screen` 형식으로 브랜치를 만들어 주세요. 커밋은 `[#12] feat: 작업 내용` 형식으로 작성하고, `Closes #12`를 적어 main 대상 PR을 올립니다. 팀원 한 명이 리뷰하고 빌드 결과를 확인한 뒤 Squash and merge로 합치고, 머지 후 작업 브랜치를 삭제합니다. 충돌이 나면 작업 브랜치에서 `git fetch origin` → `git merge origin/main` → 충돌 수정 및 `git add` → `git commit` → `git push` 순서로 해결합니다.

## 자동 검사

PR의 **Checks → Android checks**에서 빌드·단위 테스트·Lint 결과를 확인합니다. 테스트 코드가 없는 경우 `NO-SOURCE`는 테스트가 실행되지 않은 상태입니다. 실제 기기 확인이 필요한 변경은 PR에 기기와 확인 결과를 적습니다. CodeRabbit 리뷰가 연결된 경우 지적 사항도 확인합니다.
