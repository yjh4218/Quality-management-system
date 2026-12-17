# QMS/IMS 로컬 전 화면 자동 QA · 데이터 저장 검증 · 버튼 위치 전수 감사 및 개선 계획서

- **감사 일시**: 2026-12-17 (격리 로컬 CI 환경: `http://localhost:8080` `--spring.profiles.active=ci` H2 인메모리 DB + `http://localhost:4173` `vite preview` 프로덕션 빌드)
- **감사 원칙**: **프로덕션 코드 수정 0줄** (`backend/src/`, `frontend/src/` 무변경), Playwright 실브라우저 DOM/좌표/네트워크/콘솔 실측 기반
- **감사 스크립트**: [run-full-ui-qa.mjs](file:///e:/AI/internal-management-system/frontend/scripts/run-full-ui-qa.mjs)
- **원천 실측 데이터**: [full_ui_qa_results.json](file:///e:/AI/internal-management-system/qa-reports/full_ui_qa_results.json), [targeted_save_qa.json](file:///e:/AI/internal-management-system/qa-reports/targeted_save_qa.json)

---

## 1. [QA 실행 요약표]

| 점검 항목 | 실측 수치 | 판정 | 핵심 요약 |
|---|---:|:---:|---|
| **점검한 총 화면 수** | **73개 화면** | 완료 | 사이드바 전체 그룹 + `Ctrl+K` 핵심 메뉴 순회 (`1440×900`, `1280×800`, `1024×768`) |
| **버튼 4구역 규칙 준수 화면** | **35개 화면** | PASS | `입고 품질 관리`, `필수 품질서류 관리`, `결재함(7종)`, `통제문서(DMS)`, `규제보고(Vigilance)`, `설계개발(DHF)`, `제품코드별 포장재 조회` 등 |
| **버튼 4구역 규칙 위반 화면** | **38개 화면** | **FAIL** | **21개 화면**에서 `🔍 조회`와 `♻️ 초기화` 순서 반전 및 상단 툴바 혼재, **13개**에서 보조 버튼 우측 혼재/저장 위치 이탈, **6개**에서 `1280×800` 우측 넘침 또는 하단 페이지네이션 잘림 |
| **데이터 입력·수정·저장 E2E 검증** | **PASS 4 / FAIL 4** | **P0 결함** | **PASS**: 입고품질 COA 업로드(`200`) & 일괄 저장(`200`), 제조사 저장(`200`), 권한 저장(`200`), MDI 탭 복귀 데이터 유지 (`1건`, `No Rows` 0건)<br>**FAIL**: 입고품질 4종 드롭다운(`PortalSelectCellEditor`) 값 미반영(P0), `제품코드 마스터` 무게 `NaN` 노출(P0), 포장사양서/유통채널/클레임 드로어 클릭 타임아웃, 생산감리 필수검증 미충족 |
| **콘솔 에러 (`console.error`)** | **9건** | **WARN/FAIL** | 비로그인 `/api/auth/me` `401` (1건) 제외 시 **실화면 8건** (`SCR_NOTION_PRODUCT` 400, `SCR_DYNAMIC_CLAIM` 400, `official-records/kpi` 409, `csv-validation/projects` 409) |
| **런타임 예외 (`pageerror`)** | **0건** | PASS | 전 73개 화면 React 크래시·화이트스크린 0건 |
| **HTTP `4xx`/`5xx` (실화면 순회)** | **5건** | **FAIL** | `/api/auth/me` `401` (로그인 전), `/api/dynamic/screens/by-code/SCR_NOTION_PRODUCT/meta` **`400`**, `/api/dynamic/screens/by-code/SCR_DYNAMIC_CLAIM/meta` **`400`**, `/api/official-records/kpi` **`409`**, `/api/csv-validation/projects` **`409`** |
| **셀 데이터 포맷 오류 (`NaN` 등)** | **재현 확인 (P0)** | **FAIL** | `ProductListPage.jsx:370`에서 `Product.weight` 문자열(`"250g"`) 입력 시 **`NaN`** 출력 확인 (`test_products_nan_weight_scrolled.png`) |
| **1024×768 횡스크롤 넘침** | **0건** | PASS | 전 73개 화면 `documentElement.scrollWidth <= innerWidth` 유지 (단, `1280×800`에서 `사용자 승인 관리` 버튼 우측 넘침 1건 발생) |

---

## 2. [화면별 버튼 위치 감사 결과표] (위반 38개 화면 전수 목록)

> **표준 4구역 기준**
> - **규칙 1**: `♻️ 초기화` · `🔍 조회`는 **검색 필터 박스 내부 우측**에 위치하며 **`초기화`가 `조회`보다 왼쪽** (`초기화.left < 조회.left`)
> - **규칙 2**: `+ 신규 등록` · `💾 저장` · `🔄 동기화`는 **상단 헤더 우측**에 배치
> - **규칙 3**: `📌 열고정` · `🎨 색상 범례` · `⚙️ 서식 설정` · `📊 다운로드` 등 보조 버튼은 **좌측/보조 툴바**로 분리
> - **규칙 4**: 버튼 세로 줄바꿈, 하단 페이지네이션 뷰포트 잘림, 우측 뷰포트 넘침(`1280×800`) 금지

| No | 화면명 | 파일명 (`frontend/src/`) | 현재 조회 / 초기화 위치 (`1440×900`) | 현재 등록 / 저장 위치 (`1440×900`) | 표준 위반 내용 (실측 좌표 근거) |
|:---:|---|---|---|---|---|
| 1 | 👥 사용자 승인 관리 | `UserManagementPage.jsx` | `🔍 조회 (1277,106)` / `♻️ 초기화 (1341,106)` | - (행 내 `비번 초기화` `right:1659`) | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:106`) · **규칙4**(`1280×800`에서 `비번 초기화` `right:1659 > 1280` 우측 넘침) |
| 2 | 🔐 권한 관리 | `RoleManagementPage.jsx` | `🔍 조회 (1277,95)` / `♻️ 초기화 (1341,95)` | `➕ 신규 권한 등록 (1309,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:95`) |
| 3 | 🕒 사용자 접근 로그 | `AccessLogPage.jsx` | `🔍 조회 (1277,97)` / `♻️ 초기화 (1341,97)` | - | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:97`) |
| 4 | 📜 시스템 변경 이력 | `LogManagementPage.jsx` | `🔍 조회 (1277,97)` / `♻️ 초기화 (1341,97)` | - | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:97`) |
| 5 | 🐞 버그 리포트 관리 | `BugReportPage.jsx` | `🔍 조회 (1277,98)` / `♻️ 초기화 (1341,98)` | - | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:98`) |
| 6 | ⚡ 시스템 속도 측정 센터 | `SystemBenchmarkPage.jsx` | `🔍 조회(GET) 측정 (485,147)` / 초기화 없음 | `✍️ CUD 측정 (606,147)` | **규칙1**(조회 좌측 치우침 `right:598`) · **규칙2**(CUD 버튼 좌측 치우침 `right:763`) |
| 7 | 📖 가이드 관리 | `GuideManagementPage.jsx` | `🔍 조회 (1277,97)` / `♻️ 초기화 (1341,97)` | `➕ 신규 가이드 (1300,61)` · `🔄 동기화 (1129,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:97`) |
| 8 | 🎨 대시보드 제작/관리 | `DashboardManagementPage.jsx` | `🔍 조회 (1349,95)` / 초기화 없음 | - | **규칙1**(조회 버튼이 필터 박스가 아닌 상단 툴바 `top:95` 위치) |
| 9 | 🗑️ 데이터 복구 (휴지통) | `TrashBinPage.jsx` | `🔍 조회 (1277,97)` / `♻️ 초기화 (1341,97)` | - | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:97`) |
| 10 | 📧 제조사 전달 메일 관리 | `MailTemplatePage.jsx` | `🔍 조회 (1277,151)` / `♻️ 초기화 (1341,151)` | `+ 새 메일 양식 추가 (1307,61)` | **규칙1**(순서 반전 `1341>1277`, `1280`에서도 `1181>1117`) |
| 11 | 🔔 알림 설정 관리 | `NotificationSettingsPage.jsx` | - | `➕ 신규 알림 유형 추가 (1283,85)` / `저장 (1320,344)` | **규칙2**(`저장` 버튼이 상단 헤더 우측이 아닌 하단 카드 `top:344`에 위치) |
| 12 | 📁 화면 및 메뉴 관리 | `ScreenMenuManagementPage.jsx` | - | `➕ 신규 메뉴 등록하기 (939,534)` | **규칙2**(신규 등록 버튼이 중단 카드 내부 `top:534`/`1280` `top:552` 위치) |
| 13 | 📢 전체공지 | `AnnouncementManagementPage.jsx` | `🔍 조회 (1277,95)` / `♻️ 초기화 (1341,95)` | `➕ 신규 전체공지 작성 (1291,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:95`) |
| 14 | 📦 제품코드 마스터 | `ProductListPage.jsx` | `⭐ 마스터 조회 (309,88)` · `🔍 조회 (628,88)` / `♻️ 초기화 (840,88)` | `+ 신규 제품 등록 (1322,51)` | **규칙1**(상단 툴바 `top:88` 혼재, `조회` 좌측 치우침 및 `초기화`가 `조회`보다 우측에 위치 — `ProductListPage.jsx:624-643`) |
| 15 | 🏷️ 브랜드 마스터 관리 | `BrandManagementPage.jsx` | `🔍 조회 (1277,97)` / `♻️ 초기화 (1341,97)` | `➕ 브랜드 등록 (1321,62)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:97`) |
| 16 | 🌐 유통 채널 관리 | `SalesChannelManagement.jsx` | `🔍 조회 (1279,97)` / `♻️ 초기화 (1341,97)` | `➕ 신규 채널 등록 (1310,61)` | **규칙1**(순서 반전 `1341>1279`, 상단 툴바 위치 `top:97`) |
| 17 | 🧪 성분 안전성 검토 | `IngredientCompliancePage.jsx` | `🔍 규제 성분 DB 조회 (302,193)` | - | **규칙1**(조회 버튼이 검색창 우측이 아닌 좌측 `right:402`에 위치) |
| 18 | 📏 구성품 BOM 마스터 관리 | `BomMasterPage.jsx` | `🔍 조회 (1277,95)` / `♻️ 초기화 (1341,95)` | `➕ 신규 구성품 등록 (1300,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:95`) |
| 19 | ⚙️ BOM 유형 설정/관리 | `BomCategoryManagementPage.jsx` | `🔍 조회 (1346,95)` | - | **규칙1**(조회 버튼이 상단 툴바 `top:95` 위치) |
| 20 | 🏭 제조사 정보 관리 | `ManufacturerManagementPage.jsx` | `🔍 조회 (1277,95)` / `♻️ 초기화 (1341,95)` | `➕ 신규 제조사 등록 (1300,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:95`) |
| 21 | 📂 제조사 구분 관리 | `ManufacturerCategoryPage.jsx` | `🔍 조회 (1346,95)` | `구분 추가 (1331,170)` | **규칙1**(조회 버튼이 상단 툴바 `top:95` 위치) |
| 22 | 📝 제조사 Audit 관리 | `ManufacturerAuditPage.jsx` | `🔍 조회 (1277,97)` / `♻️ 초기화 (1341,97)` | `+ 신규 Audit 등록 (1309,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:97`) |
| 23 | 📸 신제품 생산감리 | `ProductionAuditPage.jsx` | `🔍 조회 (1283,91)` / `♻️ 초기화 (1348,91)` | `➕ 신규 감리 등록 (1315,51)` | **규칙1**(순서 반전 `1348>1283`, 상단 툴바 `top:91` 혼재 — `ProductionAuditPage.jsx:668-685`) |
| 24 | 📋 포장공정 템플릿 관리 | `PackagingTemplatePage.jsx` | `🔍 조회 (1277,95)` / `♻️ 초기화 (1341,95)` | `➕ 신규 템플릿 등록 (1300,61)` | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:95`) |
| 25 | 📐 포장공간비율 계산기 | `PackagingSpaceRatioCalculatorPage.jsx` | `♻️ 초기화 (689,969)` | `➕ 용기 추가 (688,456)` | **규칙2**(`➕ 용기 추가`가 중단 좌측 `top:456, right:761`에 치우침) |
| 26 | 📜 성적서 요청 이력 | `CoaRequestHistoryPage.jsx` | `🔍 조회 (694,195)` / `초기화 (761,194)` | - | **규칙1**(순서 반전 `761>694`, 우측 정렬 미흡 `right:753`) |
| 27 | 📄 시장출하 적부판정 기록 | `MarketReleaseRecordPage.jsx` | `🔍 조회 (1277,95)` / `♻️ 초기화 (1341,95)` | - | **규칙1**(순서 반전 `1341>1277`, 상단 툴바 위치 `top:95`) |
| 28 | 🔍 클레임 조회 및 입력 | `ClaimManagementPage.jsx` | `🔍 조회 (683,88)` / `♻️ 초기화 (748,88)` | `+ 신규 클레임 접수 (1314,51)` | **규칙1**(상단 툴바 `top:88` 혼재, 순서 반전 `748>683`, 우측 미정렬 `right:741` — `ClaimManagementPage.jsx:472-488`) |
| 29 | 🩺 불만·이상사례 평가 | `ComplaintSafetyManagementPage.jsx` | `♻️ 초기화 (1257,531)` / `🔍 조회 (1332,531)` | `+ 신규 접수 (1275,54)` | **규칙4**(`1280×800`에서 하단 페이지네이션 뷰포트 잘림 `bottom:857 > vh:800`) |
| 30 | 🎓 교육훈련 및 자격관리 | `TrainingManagementPage.jsx` | `초기화 (1349,426)` | `📝 등록 (1289,207)` · `📥 CSV (1179,206)` | **규칙3**(보조 `CSV 내보내기`가 상단 우측 핵심 액션 옆에 혼재) |
| 31 | ⚠️ 위험관리 (ISO 14971) | `RiskManagementPage.jsx` | `♻️ 초기화 (1253,936)` / `🔍 조회 (1332,936)` | `➕ 신규 위험성평가 (1242,61)` | **규칙4**(`1440×900` & `1280×800` 모두 상단 가이드+KPI+FMEA 매트릭스로 인해 필터 `top:936` 및 하단 페이지네이션 `bottom:1158` 뷰포트 하단 이탈) |
| 32 | 🔄 변경관리 | `ChangeControlManagementPage.jsx` | `♻️ 초기화 (1254,429)` / `🔍 조회 (1329,429)` | `➕ 신규 변경요청 (1111,54)` · `📥 CSV (1224,54)` | **규칙3**(`CSV 내보내기` 우측 혼재) · **규칙1**(`1280` 좁아짐 시 조회 `right:426` 좌측 이동) |
| 33 | 🏭 공급업체·위탁제조 관리 | `SupplierManagementPage.jsx` | `필터 초기화 (1018,471)` | `+ 적격성 등록 (1288,66)` | **규칙4**(`1280×800`에서 하단 페이지네이션 잘림 `bottom:826 > vh:800`) |
| 34 | 🌐 외부연계 및 추적성 | `TraceabilityManagementPage.jsx` | - | `🔄 외부 연계 & 수기 대사 (571,459)` | **규칙2**(동기화 버튼이 상단 헤더 우측이 아닌 하단 좌측 `top:459, right:785` 위치) |
| 35 | ⚠️ 부적합품 관리 (NCR) | `NonConformanceManagementPage.jsx` | `🔍 조회 (1245,431)` / `초기화 (1356,431)` | `➕ 신규 NCR 보고 (1274,43)` | **규칙1**(순서 반전 `1356>1245`, `1280` 우측 미정렬) · **규칙4**(`1280×800` 하단 페이지네이션 잘림 `bottom:868 > vh:800`) |
| 36 | 🛡️ 시정 및 예방조치 (CAPA) | `CapaManagementPage.jsx` | `♻️ 필터 초기화 (1230,548)` | `➕ 신규 CAPA 발의 (1299,54)` · `📥 CSV (1189,54)` | **규칙2/3**(`CSV` 우측 혼재, `1280`에서 신규 버튼 좌측 이동 `right:529`) · **규칙4**(`1280×800` 하단 페이지네이션 잘림 `bottom:855 > vh:800`) |
| 37 | 🛠️ 시설·교정·유지보수 | `FacilityManagementPage.jsx` | - | `➕ 신규 장비 등록 (1308,54)` · `📊 CSV (1112,54)` | **규칙3**(보조 `CSV 내보내기` 버튼이 우측 핵심 등록 버튼 바로 옆에 혼재) |
| 38 | 📋 내부심사·경영검토 | `InternalAuditManagementPage.jsx` | `♻️ 초기화 (916,412)` | `+ 신규 심사 계획 (1295,56)` · `📥 CSV (1098,56)` | **규칙3**(보조 `CSV 내보내기` 버튼이 우측 핵심 등록 버튼 바로 옆에 혼재) |

*(참고: 표준 4구역을 모두 충족한 대표 화면은 [QualitySearchFilter.jsx](file:///e:/AI/internal-management-system/frontend/src/components/QualitySearchFilter.jsx) 기반의 **입고 품질 관리**이며, 상단 우측 `💾 저장`/`🔄 WMS 동기화`, 좌측/중단 보조 툴바, 검색박스 우측 하단 `♻️ 초기화` → `🔍 조회` 배치를 정확히 따릅니다.)*

---

## 3. [데이터 저장 & 기능 결함 상세표 (심각도순)]

| 심각도 | 화면명 | 현상 및 재현 경로 (실측 증거) | 코드 레벨 근본 원인 (`파일:라인`) | 스크린샷 / JSON 경로 |
|:---:|---|---|---|---|
| **P0** | **입고 품질 관리** (`QualityManagementPage`) | `입고검사 단계` 등 4개 드롭다운(`inboundInspectionStatus`, `inboundInspectionResult`, `controlSampleStatus`, `finalInspectionResult`) 클릭 시 포털 드롭다운은 셀 바로 아래(`x=863.98, y=522.30`)에 정상 열리나(`dd1Open: true`), **`검사 중`/`적합`을 클릭해도 셀 텍스트가 `"검사 대기"`/`"판정 중"` 그대로 유지**되고 노란색(`row-dirty-yellow`) 미저장 강조 및 `F5` 후 DB 반영 모두 **완전 실패**.<br>*(반면 셀 내 COA 파일 업로드는 `200 OK`, 노란색 3셀 강조 후 `💾 저장 (1)` 클릭 시 `PUT /api/quality/inbound/batch` `200 OK` 정상)* | **AG-Grid v35(`ag-grid-react: 35.1.0`) Reactive Custom Editor 계약 미준수 + Popup/Focus 손실 경합**:<br>1. AG-Grid v35(`index.esm.mjs:1526-1575, 2012-2016`)는 기본 `reactiveCustomComponents=true` 상태에서 `CellEditorComponentProxy`를 사용하며 `getValue()`가 오직 `props.onValueChange(value)`로 갱신된 `this.value`만 반환함(`forwardRef` `getValue()` 무시).<br>2. [PortalSelectCellEditor.jsx:16,23-26,70-74](file:///e:/AI/internal-management-system/frontend/src/components/common/PortalSelectCellEditor.jsx#L16-L74)는 `props.onValueChange`를 전혀 호출하지 않고 `valueRef.current`만 바꾼 뒤 `stopEditing(false)`를 호출해 항상 초기값(`"검사 대기"`)으로 커밋되므로 `onCellValueChanged`가 미발생.<br>3. 추가로 `isPopup: () => false` 및 `document.body` 포털에 `ag-custom-component-popup` 클래스가 없어 `stopEditingWhenCellsLoseFocus={true}`([QualityManagementPage.jsx:959](file:///e:/AI/internal-management-system/frontend/src/QualityManagementPage.jsx#L959))와 `mousedown` 포커스 이탈 경합 발생. | [test_quality_after_dropdown.png](file:///e:/AI/internal-management-system/qa-reports/full-qa-screenshots/test_quality_after_dropdown.png)<br>[test_quality_after_f5.png](file:///e:/AI/internal-management-system/qa-reports/full-qa-screenshots/test_quality_after_f5.png)<br>[targeted_save_qa.json](file:///e:/AI/internal-management-system/qa-reports/targeted_save_qa.json) |
| **P0** | **제품코드 마스터** (`ProductListPage`) | 제품 중량(`weight`)에 텍스트 단위 포함 값(`"250g"`, `"50g"`, `"-"`)이 저장된 경우 그리드 **`제품 체적 > 무게(g)` 셀에 `NaN`이 그대로 노출**됨. | 백엔드 엔티티 [Product.java:150](file:///e:/AI/internal-management-system/backend/src/main/java/com/example/ims/entity/Product.java#L147-L150)는 `private String weight;`("50g" 등 텍스트)로 정의되어 있으나, 프론트 [ProductListPage.jsx:370](file:///e:/AI/internal-management-system/frontend/src/ProductListPage.jsx#L367-L413)가 `valueFormatter: p => p.value != null ? Number(p.value).toLocaleString() : ''`로 `Number.isNaN()` 검증 없이 `Number()` 변환을 수행(`W/L/H`, 인/아웃박스, 포장재 9개 무게 컬럼 전체 동일 취약). | [test_products_nan_weight_scrolled.png](file:///e:/AI/internal-management-system/qa-reports/full-qa-screenshots/test_products_nan_weight_scrolled.png) |
| **P0** | **공식 원본·전자서명** / **CSV 밸리데이션** (`OfficialRecordPolicy`, `CsvValidation`) | 각 화면 최초 진입 시 `GET /api/official-records/kpi` 및 `GET /api/csv-validation/projects` 요청에서 **`409 Conflict` (`DataIntegrityViolationException`)** 발생 및 콘솔 에러 출력. | 화면 마운트 시 KPI·목록 API가 **병렬 `GET`**으로 호출되며, [OfficialRecordPolicyService.java:415-464](file:///e:/AI/internal-management-system/backend/src/main/java/com/example/ims/service/OfficialRecordPolicyService.java#L415-L464) 및 `CsvValidationService.java:66,477,514`가 `@Transactional` 메서드 내부에서 `this.ensureDefaultsLoaded()`를 호출.<br>Spring `@Transactional` 커밋 전에 `synchronized` 블록이 먼저 해제되어 두 번째 스레드가 `count() == 0`을 읽고 동일 유니크 키(`sectionCode`/`policyCode`/`projectCode`)를 중복 `INSERT` → [GlobalExceptionHandler.java:341-348](file:///e:/AI/internal-management-system/backend/src/main/java/com/example/ims/exception/GlobalExceptionHandler.java#L341-L348)가 `409 Conflict` 반환. | [full_ui_qa_results.json](file:///e:/AI/internal-management-system/qa-reports/full_ui_qa_results.json) (`HTTP_ERRORS`) |
| **P1** | **제품 메타 그리드** / **클레임 다이나믹 분석** (`DynamicScreenRenderer`) | 사이드바 메뉴 클릭 시 `GET /api/dynamic/screens/by-code/SCR_NOTION_PRODUCT/meta` 및 `SCR_DYNAMIC_CLAIM/meta`가 **`400 Bad Request`** (`존재하지 않는 동적 화면 코드`)를 반환하고 빈 화면 표시. | `SCR_NOTION_PRODUCT`, `SCR_DYNAMIC_CLAIM` 화면 정의가 Flyway 마이그레이션([V119](file:///e:/AI/internal-management-system/backend/src/main/resources/db/migration/V119__dynamic_screen_indexes_and_seeds.sql), `V120`)에만 존재하고 CI/초기 시더(`SystemInitializationService.java`)에는 `dynamic_menu`만 등록되고 `dynamic_screen` 시드가 누락됨. | [full_ui_qa_results.json](file:///e:/AI/internal-management-system/qa-reports/full_ui_qa_results.json) (`CONSOLE_ERRORS`) |
| **P1** | **입고 품질 관리** (Toast 위치 + 더블클릭 경합) | 1) COA 업로드 등 안내 Toast(`.Toastify__toast-container--top-right`)가 우상단 **`💾 저장` 버튼 위를 직접 덮어 수 초간 클릭을 차단**.<br>2) 드롭다운 편집을 위해 셀을 더블클릭하면 `QualityDetailDrawer`가 동시에 열려 편집 화면을 가림. | 1) `App.jsx` ToastContainer 기본 `top-right` 배치가 표준 헤더 우측 핵심 액션(`저장`, `신규 등록`) 좌표와 중첩.<br>2) [QualityManagementPage.jsx:956-958](file:///e:/AI/internal-management-system/frontend/src/QualityManagementPage.jsx#L956-L958)에서 편집 가능 셀에 `singleClickEdit={true}`와 `onRowDoubleClicked={p => handleRowAction(p.data)}`가 동시 활성화되어 더블클릭 시 상세 드로어가 열림. | `task-8925` / `task-8933` 실행 로그 (`Toastify__toast` 및 `drawer-header` pointer intercept) |
| **P1** | **전 화면 버튼 배치 불일치 (38개 화면)** & **`1280×800` 잘림/넘침 (6개 화면)** | 1) 21개 조회 화면에서 `🔍 조회`와 `♻️ 초기화`가 상단 툴바에 배치되고 순서가 반전(`조회` 좌 / `초기화` 우).<br>2) `사용자 승인 관리` `1280×800`에서 우측 액션 버튼 `right:1659 > 1280` 넘침 + 왼쪽 컨테이너 스크롤 잘림.<br>3) `위험관리(ISO 14971)`(`bottom:1158`), `불만·이상사례`(`857`), `공급업체`(`826`), `NCR`(`868`), `CAPA`(`855`)에서 하단 페이지네이션이 뷰포트 아래로 밀려 잘림. | [ProductListPage.jsx:624-643](file:///e:/AI/internal-management-system/frontend/src/ProductListPage.jsx#L624-L643), [ClaimManagementPage.jsx:472-488](file:///e:/AI/internal-management-system/frontend/src/ClaimManagementPage.jsx#L472-L488), [ProductionAuditPage.jsx:668-685](file:///e:/AI/internal-management-system/frontend/src/ProductionAuditPage.jsx#L668-L685) 등 개별 페이지 툴바에 `조회`/`초기화`가 하드코딩됨.<br>eQMS 5개 페이지는 상단 요약·가이드·매트릭스 높이가 과도해 고정 높이 그리드가 뷰포트(`800px`/`900px`) 밖으로 밀림. | [audit__사용자_승인_관리.png](file:///e:/AI/internal-management-system/qa-reports/full-qa-screenshots/audit__사용자_승인_관리.png)<br>[audit__위험관리_ISO_14971.png](file:///e:/AI/internal-management-system/qa-reports/full-qa-screenshots/audit__위험관리_ISO_14971.png) |
| **P2** | **드로어 탭/저장 버튼 클릭 지연·검증 UX** | `ProductDrawer` 내 `포장재 정보 및 사양서` 탭, `SalesChannel` / `Claim` 드로어 저장 시 짧은 타임아웃(2.5s) 내 클릭이 지연되거나, `신제품 생산감리` 필수값 미입력 시 별도 포커스 이동 없이 API 미호출(`NO_API_OR_VALIDATION`). | 드로어 오픈 애니메이션·비동기 하위 API 로딩 중 탭 버튼 안정화 지연 및 필수 입력 필드 인라인 하이라이트/스크롤 가이드 부족. | [targeted_save_qa.json](file:///e:/AI/internal-management-system/qa-reports/targeted_save_qa.json) |
| **P2** | **비로그인 초기 화면 `/api/auth/me` `401` 콘솔 출력** | 로그인 화면 첫 로드 시 `GET /api/auth/me` `401`이 콘솔 에러로 기록됨. | 세션 미보유 상태에서 부트스트랩 인증 확인 호출 시 브라우저 콘솔에 `401` 네트워크 에러 출력(기능상 정상이나 QA 노이즈 유발). | [full_ui_qa_results.json](file:///e:/AI/internal-management-system/qa-reports/full_ui_qa_results.json) |

*(참고: 이번 감사에서 **MDI 상단 탭 전환 유지**(`입고 품질 관리` 1건 → `제품코드 마스터` 1건 → `입고 품질 관리` 복귀 시 1건 유지, `No Rows To Show` 미발생), **제조사 정보 저장**(`200`), **권한 설정 저장**(`200`), **변경관리/공급업체/공지 조회**(`200`)는 모두 정상 동작이 확인되었습니다.)*

---

## 4. [단계별 개선 계획서 (Roadmap)]

### Phase 1 — P0 치명 결함 즉시 수정 (데이터 미저장 · `NaN` · `409`)

1. **`PortalSelectCellEditor.jsx` & `QualityManagementPage.jsx` — 입고품질 드롭다운 저장 완전 복구**
   - **수정 파일**: [PortalSelectCellEditor.jsx](file:///e:/AI/internal-management-system/frontend/src/components/common/PortalSelectCellEditor.jsx), [QualityManagementPage.jsx](file:///e:/AI/internal-management-system/frontend/src/QualityManagementPage.jsx)
   - **개선 내용**:
     - `PortalSelectCellEditor`를 AG-Grid v35 `reactiveCustomComponents` 표준에 맞게 `props.onValueChange?.(val)` 호출(또는 `useGridCellEditor` 적용)로 전환해 선택 즉시 `CellEditorComponentProxy.value`를 갱신하고 `onCellValueChanged`가 100% 발화되게 수정.
     - 포털 루트 `.portal-select-backdrop` / `.portal-select-dropdown`에 **`ag-custom-component-popup`** 클래스를 부여하고, 옵션 클릭 핸들러 및 `stopEditing(false)` 타이밍이 `stopEditingWhenCellsLoseFocus={true}`와 충돌하지 않도록 수정.
   - **검증 기준**: Playwright에서 **실제 `.click()`** (우회 `dispatchEvent` 금지)으로 4개 드롭다운(`입고검사 단계`, `입고 검사 결과`, `관리품 확인`, `완제품 검사 결과`) 변경 시 ① 셀 텍스트 즉시 변경, ② 행 `row-dirty-yellow`(`#fef9c3`) 강조, ③ `💾 저장` 클릭 시 `PUT /api/quality/inbound/batch` `200 OK`, ④ `F5` 새로고침 후 DB 값 유지.

2. **`ProductListPage.jsx` — `무게(g)` 등 수치 포맷터 `NaN` 원천 차단**
   - **수정 파일**: [ProductListPage.jsx](file:///e:/AI/internal-management-system/frontend/src/ProductListPage.jsx#L367-L413)
   - **개선 내용**:
     - 공용 헬퍼 `formatNumericDisplay(val)` 작성: `null`/`undefined`/`""`면 `""`, 숫자로 파싱 가능(`!Number.isNaN(Number(val))` && `String(val).trim() !== ''`)할 때만 `Number(val).toLocaleString()`, `"250g"`·`"-"` 같은 텍스트는 **원문 그대로 반환**해 `NaN` 노출 원천 차단.
     - `width`, `length`, `height`, `weight`, `inboxQuantity`, `inboxWeight`, `outboxQuantity`, `outboxWeight`, `palletQuantity`, `weightBody`~`weightEtc` 전체 적용.
   - **검증 기준**: `weight="250g"` 품목 조회 시 그리드에 `"NaN"` 0건(`"250g"` 표시) 확인.

3. **`OfficialRecordPolicyService.java` & `CsvValidationService.java` — 병렬 `GET` 시 `409 Conflict` 제거**
   - **수정 파일**: [OfficialRecordPolicyService.java](file:///e:/AI/internal-management-system/backend/src/main/java/com/example/ims/service/OfficialRecordPolicyService.java), [CsvValidationService.java](file:///e:/AI/internal-management-system/backend/src/main/java/com/example/ims/service/CsvValidationService.java)
   - **개선 내용**:
     - `GET` 요청(`getKpi()`, `getAllProjects()`, `getAllPart11Assessments()`, `getAllPolicies()`) 내부의 런타임 자동 시딩을 제거하고 `ApplicationReadyEvent` 또는 `@PostConstruct`/Flyway/락 기반 1회성 초기화(`REQUIRES_NEW` + 중복 예외 방어)로 이관.
   - **검증 기준**: 해당 화면 최초 진입 및 병렬 새로고침 시 `409 Conflict` 0건, `./mvnw test` 100% PASS.

4. **`SystemInitializationService.java` — CI/초기 환경 동적 화면 `400` 해소**
   - **수정 파일**: [SystemInitializationService.java](file:///e:/AI/internal-management-system/backend/src/main/java/com/example/ims/service/SystemInitializationService.java)
   - **개선 내용**: `SCR_NOTION_PRODUCT`, `SCR_DYNAMIC_CLAIM` 메뉴 시딩 시 `dynamic_screen` 및 기본 검색/그리드 메타를 함께 멱등 시딩(또는 미존재 시 친화적 빈 상태 안내).
   - **검증 기준**: `📋 제품 메타 그리드`, `📊 클레임 다이나믹 분석` 진입 시 HTTP `400` 및 콘솔 에러 0건.

---

### Phase 2 — P1 UI/UX 표준화 (전 화면 버튼 4구역 통일 · 토스트/더블클릭 경합 · 뷰포트 잘림 해소)

1. **Toast 알림 위치 변경 & 더블클릭 드로어 경합 해소**
   - **수정 파일**: [App.jsx](file:///e:/AI/internal-management-system/frontend/src/App.jsx) (`ToastContainer position="bottom-center"` 또는 `"top-center"`), [QualityManagementPage.jsx](file:///e:/AI/internal-management-system/frontend/src/QualityManagementPage.jsx#L956)
   - **개선 내용**: Toast가 우상단 `[💾 저장]`/`[+ 신규 등록]` 버튼을 가리지 않도록 중앙/하단 이동; `QualityManagementPage` 편집 셀 더블클릭 시 상세 드로어가 오동작하지 않도록 행 상세 열기는 `입고번호`/`상태` 비편집 셀 더블클릭 또는 전용 아이콘 버튼으로 분리.

2. **조회·초기화 버튼 21개 화면 위치·순서 일괄 표준화 (Rule 1)**
   - **핵심 대상**: `ProductListPage.jsx`, `ClaimManagementPage.jsx`, `ProductionAuditPage.jsx`, `UserManagementPage.jsx`, `RoleManagementPage.jsx`, `AccessLogPage.jsx`, `LogManagementPage.jsx`, `BugReportPage.jsx`, `GuideManagementPage.jsx`, `TrashBinPage.jsx`, `MailTemplatePage.jsx`, `AnnouncementManagementPage.jsx`, `BrandManagementPage.jsx`, `SalesChannelManagement.jsx`, `BomMasterPage.jsx`, `ManufacturerManagementPage.jsx`, `ManufacturerAuditPage.jsx`, `PackagingTemplatePage.jsx`, `MarketReleaseRecordPage.jsx`, `CoaRequestHistoryPage.jsx`, `NonConformanceManagementPage.jsx` 등 + `DashboardManagementPage.jsx`, `BomCategoryManagementPage.jsx`, `ManufacturerCategoryPage.jsx`, `IngredientCompliancePage.jsx`.
   - **개선 내용**: 공통 `SearchActionButtons` 컴포넌트 또는 표준 패턴을 적용해 모든 조회/초기화 버튼을 **검색 필터 박스 내부 우측 하단(`♻️ 초기화` 좌측 → `🔍 조회` 우측)**으로 통일하고, 상단 보조 툴바(`열고정`, `색상 범례`, `서식 설정`, `다운로드`)는 좌측에 정렬.

3. **핵심 액션/보조 버튼 분리(Rule 2·3) 및 `1280×800` 잘림·넘침 해소(Rule 4)**
   - **핵심 대상**: `NotificationSettingsPage.jsx`, `ScreenMenuManagementPage.jsx`, `PackagingSpaceRatioCalculatorPage.jsx`, `TraceabilityManagementPage.jsx`, `SystemBenchmarkPage.jsx`, `TrainingManagementPage.jsx`, `ChangeControlManagementPage.jsx`, `CapaManagementPage.jsx`, `FacilityManagementPage.jsx`, `InternalAuditManagementPage.jsx`.
   - **eQMS 하단 페이지네이션 잘림(5개) & `사용자 승인 관리` 우측 넘침 해소**:
     - `RiskManagementPage.jsx`, `ComplaintSafetyManagementPage.jsx`, `SupplierManagementPage.jsx`, `NonConformanceManagementPage.jsx`, `CapaManagementPage.jsx`: 상단 가이드 아코디언 기본 접힘(`collapsed=true`) 및 `flex: 1; minHeight: 0` 그리드 유연 높이 적용으로 `1280×800`에서도 하단 페이지네이션 100% 노출.
     - `UserManagementPage.jsx`: `1280×800` 그리드 가로 스크롤 컨테이너 격리(`minWidth: 0; overflow: hidden`)로 우측 버튼 넘침 및 좌측 페이지 밀림 해소.

---

### Phase 3 — P2 경미 UX 정비 & 회귀 게이트 반영

1. **드로어 저장·탭 전환 UX 안정화**: `ProductDrawer`, `SalesChannelManagement`, `ClaimDrawer`, `ProductionAuditDrawer` 필수 입력 누락 시 첫 오류 필드 자동 포커스·스크롤 및 탭 전환 버튼 비활성화 없는 비동기 로딩 분리.
2. **비로그인 `/api/auth/me` 콘솔 에러 억제**: 로그인 페이지 진입 전 세션 확인 시 `401` 기대 응답을 콘솔 에러가 아닌 정상 미인증 상태로 처리(또는 `/api/auth/session-status` `200 { authenticated: false }` 검토).
3. **영구 E2E 회귀 검증 반영**: Phase 1~2 수정 완료 후 `frontend/e2e/04-quality-and-modals.spec.js`의 `.dispatchEvent('mousedown')` 우회를 **실제 `.click()`** 검증으로 교체하고 `node scripts/run-full-ui-qa.mjs` 기준 **버튼 위반 0건 · 저장 100% PASS · HTTP 4xx/5xx 0건** 확인.


---

## 5. [1·2차 통합 수정 완료 및 최종 재감사 결과 (2026-12-17)]

### 5.1 공통 컴포넌트 및 4구역 버튼·뷰포트 일괄 표준화
- **공통 컴포넌트 수정/신규 (3종)**:
  - [SearchActionButtons.jsx](file:///e:/AI/internal-management-system/frontend/src/components/common/SearchActionButtons.jsx) (신규): 전 화면 구역 C(검색 필터 카드 우측 하단) `♻️ 초기화`(좌측) → `🔍 조회`(우측, Primary `#2563eb`) 표준 컴포넌트화.
  - [RegulatoryManualBanner.jsx](file:///e:/AI/internal-management-system/frontend/src/components/common/RegulatoryManualBanner.jsx#L24): `defaultCollapsed = true`로 기본 접힘 전환 및 패딩/여백 슬림화.
  - [DataGrid.jsx](file:///e:/AI/internal-management-system/frontend/src/components/common/DataGrid.jsx#L119-L194): 고정 `520px` 높이를 `clamp(300px, 46vh, 520px)` + `flex: 1, minHeight: 280px`로 전환하고 하단 `.pagination-container`에 `flexShrink: 0` 적용.
- **개별 화면 표준화 (38개 위반 화면 → 0건)**:
  - Batch 1 (관리자/시스템 11종): `UserManagementPage`, `RoleManagementPage`, `AccessLogPage`, `LogManagementPage`, `BugReportPage`, `GuideManagementPage`, `TrashBinPage`, `AnnouncementManagementPage`, `BrandManagementPage`, `SalesChannelManagement`, `PackagingTemplatePage`.
  - Batch 2 (기준정보/메일/설정 10종): `BomMasterPage`, `BomCategoryManagementPage`, `ManufacturerManagementPage`, `ManufacturerCategoryPage`, `ManufacturerAuditPage`, `MarketReleaseRecordPage`, `MailTemplatePage`, `DashboardManagementPage`, `NotificationSettingsPage`, `ScreenMenuManagementPage`.
  - Batch 3 (핵심 품질 7종): `ProductListPage` (`formatNumericDisplay` 보존), `ClaimManagementPage`, `ProductionAuditPage`, `CoaRequestHistoryPage`, `IngredientCompliancePage`, `SystemBenchmarkPage`, `PackagingSpaceRatioCalculatorPage`.
  - Batch 4 (eQMS 10종): `ComplaintSafetyManagementPage`, `RiskManagementPage` (`isMatrixExpanded` 기본 접힘), `SupplierManagementPage`, `NonConformanceManagementPage`, `CapaManagementPage`, `TrainingManagementPage`, `ChangeControlManagementPage`, `TraceabilityManagementPage`, `FacilityManagementPage`, `InternalAuditManagementPage`.

### 5.2 `run-full-ui-qa.mjs` 최종 재감사 실측 (`FULL_QA_EXIT: 0`)
- **총 감사 화면 수**: **73개 화면** (`1440×900`, `1280×800`, `1024×768`)
- **버튼 4구역 규칙 위반**: `38개 → 0건`
- **`1280×800` 우측 넘침 & 하단 페이지네이션 잘림**: `6개 → 0건`
  - `👥 사용자 승인 관리`: `비번 초기화` `right: 1659` → **`right: 990`** (`maxBtnRight: 998`, `pagingBottom: 621 <= 800`)
  - `🩺 불만·이상사례 평가`: `bottom: 857` → **`pagingBottom: 624 <= 800`**
  - `⚠️ 위험관리 (ISO 14971)`: `bottom: 1158` → `1440×900` **`690 <= 900`** / `1280×800` **`610 <= 800`**
  - `🏭 공급업체·위탁제조 관리`: `bottom: 826` → **`pagingBottom: 624 <= 800`**
  - `⚠️ 부적합품 관리 및 출하승인 (NCR)`: `bottom: 868` → **`pagingBottom: 618 <= 800`**
  - `🛡️ 시정 및 예방조치 (CAPA)`: `bottom: 855` → **`pagingBottom: 625 <= 800`**
- **73개 전 화면 순회 오류**: `pageerror: 0건`, `NaN` 셀: `0건`, `1024×768` 횡스크롤 넘침: `0건`, 73개 화면 순회 중 HTTP/콘솔 에러 `0건` *(참고: 스크립트 말미 Test 2.5 수동 API 목록 중 미사용 경로 `/api/approvals/pending` 호출 1건만 `404` 기록)*.
- **빌드·정적 점검**: `npm audit --omit=dev` `0 vulnerabilities`, `npm run lint:undef` `174 files / 0 violations`, `npm run build` PASS.
