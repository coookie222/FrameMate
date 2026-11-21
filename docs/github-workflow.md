# GitHub 작업 흐름

1. Issues → New issue에서 Feat/Fix/Docs/Build/Test/Perf/Refactor/Exp/Chore를 고릅니다.
2. 목적·할 일·완료 기준을 적고, 관련 작업을 링크합니다. 실명이나 다른 프로젝트의 Jira 번호는 요구하지 않습니다.
3. 작업 브랜치에서 구현한 뒤 main 대상 PR을 만듭니다. `Closes #번호`를 적으면 머지 시 이슈가 닫힙니다.
4. PR의 **Checks → Android checks**에서 빌드·단위 테스트·Lint 결과를 확인합니다.
   실행 상세의 Artifacts에서 보고서와 디버그 APK를 내려받을 수 있습니다(7일 보관).
5. CodeRabbit 리뷰를 확인하고, 실제 기기 검증이 필요한 변경은 기기와 결과를 PR에 기록합니다.

단위 테스트 소스가 없는 브랜치는 `NO-SOURCE`가 될 수 있습니다. CI 요약에 테스트 개수를 표시하며,
보고서가 없으면 경고합니다. 이를 테스트 통과로 기록하지 않습니다.

## CodeRabbit 연결 (저장소 소유자)

`.coderabbit.yaml`은 한국어 리뷰, PR 및 추가 커밋 자동 리뷰, Draft PR 리뷰를 켭니다.
설정 파일만으로 GitHub App이 설치되지는 않습니다.

1. [CodeRabbit GitHub App](https://github.com/apps/coderabbitai)에서 Install 또는 Configure를 엽니다.
2. 저장소 소유 계정을 선택하고 **Only select repositories → FrameMate**에 접근을 허용합니다.
3. [CodeRabbit 저장소 설정](https://app.coderabbit.ai/settings/repositories)에서 FrameMate가 활성화되어 있는지 확인합니다.
4. 설정 PR을 main에 머지한 뒤 새 PR을 열거나 기존 PR에 `@coderabbitai full review`를 남깁니다.
5. PR에 CodeRabbit 리뷰와 상태 검사가 실제로 생성되는지 확인합니다.

현재 설정은 AI 리뷰가 팀원의 승인을 대신하지 않도록 자동 변경 요청 승인을 사용하지 않습니다.
앱 설치, 비공개 저장소 이용 가능 여부·좌석은 소유 계정의 설정을 확인해야 합니다.
[공식 설치 안내](https://docs.coderabbit.ai/getting-started/quickstart)와
[설정 명세](https://docs.coderabbit.ai/reference/configuration)를 참고하세요.

## 필수 검사로 강제하려면 (저장소 관리자)

Settings → Rules → Rulesets 또는 Branches에서 main 보호 규칙을 설정합니다.
- PR을 통한 변경 및 팀원 승인 1명
- 실제 실행이 완료된 `Android checks` 상태 검사 필수
- CodeRabbit 연결 후 실제 체크 이름을 확인하고 필요하면 추가

연결되지 않은 검사 이름을 미리 필수로 추가하면 PR이 계속 대기하므로 실제 체크를 먼저 확인합니다.
비공개 저장소의 보호 규칙 제공 여부는 GitHub 요금제에 따라 다릅니다.
