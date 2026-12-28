/*
작성자: 최용건
작성일: 2026-12-09
설명: 로컬 테스트 화면의 인증·자원 조회·예약 및 관리자 API 연동 스크립트
*/

// 클라이언트 인증 토큰 및 선택 상태 전역 관리
const state = {
  token: sessionStorage.getItem("reservation-token") || "",
  user: null,
  resources: [],
  selectedResource: null,
  selectedSlot: null,
  editingResourceId: null,
  durationMinutes: 60
};

// DOM 조회 헬퍼 및 도메인 상태 코드 한글 매핑 정의
const byId = (id) => document.getElementById(id);
const statusNames = {
  PENDING: "승인 대기",
  APPROVED: "승인",
  IN_USE: "사용 중",
  CANCELED: "취소",
  REJECTED: "반려",
  RETURNED: "반납 완료",
  NO_SHOW: "노쇼",
  AVAILABLE: "사용 가능",
  MAINTENANCE: "점검 중",
  UNAVAILABLE: "사용 불가",
  ROOM: "회의실",
  EQUIPMENT: "장비"
};

// HTML 요소 생성 유틸리티
function element(tag, className, text) {
  const item = document.createElement(tag);
  if (className) item.className = className;
  if (text !== undefined) item.textContent = text;
  return item;
}

// 상단 알림 배너 메시지 표시 및 오류 스타일 전환
function showNotice(message, isError = false) {
  const notice = byId("notice");
  notice.textContent = message;
  notice.classList.toggle("error", isError);
  notice.hidden = !message;
}

// 세션 토큰 및 선택 상태 초기화 후 로그인 화면 복귀
function clearSession() {
  state.token = "";
  state.user = null;
  state.selectedResource = null;
  state.selectedSlot = null;
  sessionStorage.removeItem("reservation-token");
  renderSession();
}

// Bearer 토큰 포함 공통 API fetch 요청 및 오류 처리
async function request(path, options = {}) {
  const headers = new Headers(options.headers || {});
  if (state.token) headers.set("Authorization", `Bearer ${state.token}`);
  if (options.body) headers.set("Content-Type", "application/json");

  const response = await fetch(path, { ...options, headers });
  const payload = response.status === 204 ? null : await response.json();
  if (!response.ok) {
    if (response.status === 401 && state.token) clearSession();
    const detail = payload && payload.message ? payload.message : response.statusText;
    throw new Error(`HTTP ${response.status}: ${detail}`);
  }
  return payload;
}

// 인증 여부 및 ADMIN 권한에 따른 화면 섹션 노출 제어
function renderSession() {
  const authenticated = Boolean(state.user && state.token);
  byId("authSection").hidden = authenticated;
  byId("workspace").hidden = !authenticated;
  byId("logoutButton").hidden = !authenticated;
  byId("sessionLabel").textContent = authenticated
    ? `${state.user.name} · ${state.user.role}`
    : "로그인이 필요합니다";
  const isAdmin = authenticated && state.user.role === "ADMIN";
  byId("adminPanel").hidden = !isAdmin;
  byId("adminResourcesPanel").hidden = !isAdmin;
}

// 날짜·시각 포맷 변환 및 배지·빈 상태 UI 렌더링 헬퍼
function localDateTimeValue(date) {
  const pad = (value) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function localDateTimeString(date) {
  return `${localDateTimeValue(date)}:${String(date.getSeconds()).padStart(2, "0")}`;
}

function displayDateTime(value) {
  return String(value || "").replace("T", " ");
}

function badge(text, extraClass = "") {
  return element("span", `badge ${extraClass}`.trim(), statusNames[text] || text || "상태 없음");
}

function emptyMessage(container, text) {
  container.replaceChildren(element("p", "empty-state", text));
}

// 로그인·회원가입 폼 전송 및 세션 저장 후 워크스페이스 로드
async function submitAuth(form, endpoint) {
  const values = Object.fromEntries(new FormData(form).entries());
  const result = await request(endpoint, {
    method: "POST",
    body: JSON.stringify(values)
  });
  state.token = result.accessToken;
  state.user = result;
  sessionStorage.setItem("reservation-token", state.token);
  form.reset();
  renderSession();
  showNotice(`${result.name}님, 로그인되었습니다.`);
  await loadWorkspace();
}

// 사용자용 예약 가능 자원 목록 카드 렌더링
function renderResources(resources) {
  const list = byId("resourceList");
  list.replaceChildren();
  if (!resources.length) {
    emptyMessage(list, "조건에 맞는 자원이 없습니다.");
    return;
  }

  resources.forEach((resource) => {
    const card = element("article", "data-card");
    const header = element("div", "data-card-header");
    const title = element("div");
    title.append(element("h3", "", resource.name));
    title.append(element("p", "", `${resource.location}${resource.capacity == null ? "" : ` · ${resource.capacity}명`}`));
    header.append(title);
    const labels = element("div");
    labels.append(badge(resource.type), badge(resource.status, "status"));
    header.append(labels);
    card.append(header);
    const detail = [resource.description, resource.amenities, resource.category, resource.modelName]
      .filter(Boolean)
      .join(" · ");
    if (detail) card.append(element("p", "", detail));
    const actions = element("div", "card-actions");
    const choose = element("button", "button button-secondary button-small", "예약 가능 시간 보기");
    choose.type = "button";
    choose.addEventListener("click", () => selectResource(resource));
    actions.append(choose);
    card.append(actions);
    list.append(card);
  });
}

// 검색 조건 기반 자원 목록 조회 API 호출
async function loadResources() {
  const form = byId("resourceSearch");
  const params = new URLSearchParams({ page: "0", size: "100" });
  const keyword = form.elements.keyword.value.trim();
  const type = form.elements.type.value;
  if (keyword) params.set("keyword", keyword);
  if (type) params.set("type", type);
  const result = await request(`/api/resources?${params}`);
  state.resources = result.data.content;
  renderResources(state.resources);
}

// 관리자용 전체 자원 목록 조회 API 호출
async function loadAdminResources() {
  const result = await request("/api/resources?page=0&size=100");
  renderAdminResources(result.data.content);
}

// 관리자용 자원 목록 렌더링 및 수정·상태 변경·비활성화 액션 연결
function renderAdminResources(resources) {
  const list = byId("adminResourceList");
  list.replaceChildren();
  if (!resources.length) {
    emptyMessage(list, "등록된 자원이 없습니다. 자원 등록을 눌러 추가하세요.");
    return;
  }

  resources.forEach((resource) => {
    const card = element("article", "data-card");
    const header = element("div", "data-card-header");
    const title = element("div");
    title.append(element("h3", "", resource.name));
    title.append(element("p", "", `${resource.location} · ${resource.type === "ROOM" ? "회의실" : "장비"}${resource.capacity == null ? "" : ` · ${resource.capacity}명`}`));
    header.append(title);
    header.append(badge(resource.status, "status"));
    card.append(header);

    const details = [
      resource.description,
      resource.amenities,
      resource.category,
      resource.modelName,
      resource.serialNumber && `관리 번호 ${resource.serialNumber}`
    ].filter(Boolean);
    if (details.length) card.append(element("p", "", details.join(" · ")));

    const actions = element("div", "card-actions");
    addAction(actions, "수정", "button button-secondary button-small", () => beginResourceEdit(resource));
    const statusSelect = element("select", "resource-status-select");
    statusSelect.setAttribute("aria-label", `${resource.name} 상태`);
    ["AVAILABLE", "MAINTENANCE", "UNAVAILABLE"].forEach((status) => {
      const option = element("option", "", statusNames[status]);
      option.value = status;
      option.selected = status === resource.status;
      statusSelect.append(option);
    });
    actions.append(statusSelect);
    addAction(actions, "상태 변경", "button button-quiet button-small", async () => {
      if (statusSelect.value === resource.status) return;
      await request(`/api/admin/resources/${resource.id}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status: statusSelect.value })
      });
      showNotice("자원 상태가 변경되었습니다.");
      await Promise.all([loadAdminResources(), loadResources()]);
    });
    addAction(actions, "비활성화", "button button-danger button-small", async () => {
      if (!window.confirm(`"${resource.name}" 자원을 비활성화할까요?`)) return;
      await request(`/api/admin/resources/${resource.id}`, { method: "DELETE" });
      if (state.selectedResource && state.selectedResource.id === resource.id) {
        state.selectedResource = null;
        state.selectedSlot = null;
        byId("selectedResourceLabel").textContent = "먼저 자원 목록에서 예약할 자원을 선택하세요.";
        byId("availabilityForm").hidden = true;
        byId("bookingForm").hidden = true;
        byId("availabilityList").replaceChildren();
      }
      showNotice("자원이 비활성화되었습니다.");
      await Promise.all([loadAdminResources(), loadResources()]);
    });
    card.append(actions);
    list.append(card);
  });
}

// 자원 등록·수정 폼 초기화 및 닫기
function resetResourceForm() {
  const form = byId("resourceAdminForm");
  state.editingResourceId = null;
  form.reset();
  form.elements.type.disabled = false;
  byId("resourceFormTitle").textContent = "새 자원 등록";
  form.hidden = true;
}

// 신규 자원 등록 모드로 폼 열기
function beginResourceCreate() {
  resetResourceForm();
  byId("resourceAdminForm").hidden = false;
  byId("resourceAdminForm").scrollIntoView({ behavior: "smooth", block: "center" });
  byId("resourceAdminForm").elements.name.focus();
}

// 기존 자원 정보를 채워 수정 모드로 폼 열기
function beginResourceEdit(resource) {
  const form = byId("resourceAdminForm");
  state.editingResourceId = resource.id;
  byId("resourceFormTitle").textContent = `자원 수정 · ${resource.name}`;
  form.elements.name.value = resource.name;
  form.elements.type.value = resource.type;
  form.elements.type.disabled = true;
  form.elements.location.value = resource.location;
  form.elements.description.value = resource.description || "";
  form.elements.capacity.value = resource.capacity ?? "";
  form.elements.amenities.value = resource.amenities || "";
  form.elements.category.value = resource.category || "";
  form.elements.modelName.value = resource.modelName || "";
  form.elements.serialNumber.value = resource.serialNumber || "";
  form.hidden = false;
  form.scrollIntoView({ behavior: "smooth", block: "center" });
}

// 자원 폼 입력값을 API 요청 JSON 페이로드로 변환
function resourceFormPayload(form) {
  const values = Object.fromEntries(new FormData(form).entries());
  return {
    name: values.name.trim(),
    type: values.type,
    location: values.location.trim(),
    description: values.description.trim() || null,
    capacity: values.capacity === "" ? null : Number(values.capacity),
    amenities: values.amenities.trim() || null,
    category: values.category.trim() || null,
    modelName: values.modelName.trim() || null,
    serialNumber: values.serialNumber.trim() || null
  };
}

// 관리자 자원 생성(POST) 또는 수정(PUT) 요청 처리
async function saveResource(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const payload = resourceFormPayload(form);
  const isEditing = state.editingResourceId !== null;
  const path = isEditing ? `/api/admin/resources/${state.editingResourceId}` : "/api/admin/resources";
  await request(path, {
    method: isEditing ? "PUT" : "POST",
    body: JSON.stringify(payload)
  });
  showNotice(isEditing ? "자원 정보가 수정되었습니다." : "자원이 등록되었습니다.");
  resetResourceForm();
  await Promise.all([loadAdminResources(), loadResources()]);
}

// 자원 선택 및 예약 가능 시간 조회 폼 기본 구간 설정
function selectResource(resource) {
  state.selectedResource = resource;
  state.selectedSlot = null;
  byId("selectedResourceLabel").textContent = `${resource.name} · ${resource.location}`;
  byId("availabilityForm").hidden = false;
  byId("bookingForm").hidden = true;
  byId("availabilityList").replaceChildren();
  const start = new Date();
  start.setMinutes(Math.ceil((start.getMinutes() + 1) / 30) * 30, 0, 0);
  const end = new Date(start.getTime() + 4 * 60 * 60 * 1000);
  byId("availabilityForm").elements.from.value = localDateTimeValue(start);
  byId("availabilityForm").elements.to.value = localDateTimeValue(end);
  byId("availabilityForm").scrollIntoView({ behavior: "smooth", block: "center" });
}

// 선택된 자원의 예약 가능 시각 후보 조회 및 슬롯 버튼 렌더링
async function loadAvailability(form) {
  const values = Object.fromEntries(new FormData(form).entries());
  const params = new URLSearchParams({
    from: values.from,
    to: values.to,
    durationMinutes: values.durationMinutes,
    stepMinutes: values.stepMinutes
  });
  const result = await request(`/api/resources/${state.selectedResource.id}/availability?${params}`);
  state.durationMinutes = Number(values.durationMinutes);
  state.selectedSlot = null;
  byId("bookingForm").hidden = true;
  const list = byId("availabilityList");
  list.replaceChildren();
  if (!result.data.slots.length) {
    emptyMessage(list, "조회 기간 내 예약 가능한 시간이 없습니다.");
    return;
  }

  result.data.slots.forEach((slot) => {
    const button = element("button", "button button-small slot-button", displayDateTime(slot));
    button.type = "button";
    button.setAttribute("aria-pressed", "false");
    button.addEventListener("click", () => {
      state.selectedSlot = slot;
      list.querySelectorAll(".slot-button").forEach((item) => item.setAttribute("aria-pressed", "false"));
      button.setAttribute("aria-pressed", "true");
      const start = String(slot).slice(0, 16);
      byId("bookingForm").elements.startTime.value = start;
      byId("bookingForm").hidden = false;
    });
    list.append(button);
  });
}

// 내 예약 목록 조회 및 렌더링
async function loadMyReservations() {
  const result = await request("/api/reservations/me?page=0&size=100");
  renderReservations(byId("myReservations"), result.data.content, false);
}

// 관리자 전체 예약 목록 조회 및 상태 필터 적용
async function loadAdminReservations() {
  const params = new URLSearchParams({ page: "0", size: "100" });
  const status = byId("adminReservationStatus").value;
  if (status) params.set("status", status);
  const result = await request(`/api/admin/reservations?${params}`);
  renderReservations(byId("adminReservations"), result.data.content, true);
}

// 사용자 및 관리자 예약 목록 카드와 상태 전이 버튼 렌더링
function renderReservations(container, reservations, isAdmin) {
  container.replaceChildren();
  if (!reservations.length) {
    emptyMessage(container, "표시할 예약이 없습니다.");
    return;
  }

  reservations.forEach((reservation) => {
    const card = element("article", "data-card");
    const header = element("div", "data-card-header");
    const title = element("div");
    title.append(element("h3", "", `${reservation.resourceName} · ${reservation.purpose}`));
    title.append(element("p", "", `${displayDateTime(reservation.startTime)} – ${displayDateTime(reservation.endTime)}`));
    header.append(title);
    header.append(badge(reservation.status, "status"));
    card.append(header);
    if (isAdmin) card.append(element("p", "", `신청자: ${reservation.userName} · 예약 #${reservation.id}`));
    if (reservation.rejectReason) card.append(element("p", "", `반려 사유: ${reservation.rejectReason}`));
    if (isAdmin && reservation.noShowCorrectionReason) {
      card.append(element("p", "", `노쇼 정정 사유: ${reservation.noShowCorrectionReason}`));
      card.append(element("p", "", `정정 처리: ${displayDateTime(reservation.noShowCorrectedAt)} · ${reservation.noShowCorrectedByName}`));
    }

    const actions = element("div", "card-actions");
    if (!isAdmin && ["PENDING", "APPROVED"].includes(reservation.status)) {
      addAction(actions, "취소", "button button-quiet button-small", async () => {
        await request(`/api/reservations/${reservation.id}/cancel`, { method: "PATCH" });
        showNotice("예약이 취소되었습니다.");
        await loadMyReservations();
      });
    }
    if (!isAdmin && reservation.status === "APPROVED") {
      addAction(actions, "사용 시작", "button button-primary button-small", async () => {
        await request(`/api/reservations/${reservation.id}/start`, { method: "PATCH" });
        showNotice("사용이 시작되었습니다.");
        await loadMyReservations();
      });
    }
    if (!isAdmin && reservation.status === "IN_USE") {
      addAction(actions, "사용 완료", "button button-secondary button-small", async () => {
        await request(`/api/reservations/${reservation.id}/complete`, { method: "PATCH" });
        showNotice("사용이 완료되었습니다.");
        await loadMyReservations();
      });
    }
    if (isAdmin && reservation.status === "PENDING") {
      addAction(actions, "승인", "button button-primary button-small", () => adminAction(reservation.id, "approve"));
      addAction(actions, "반려", "button button-quiet button-small", async () => {
        const rejectReason = window.prompt("반려 사유를 입력하세요.");
        if (rejectReason === null) return;
        if (!rejectReason.trim()) throw new Error("반려 사유를 입력해야 합니다.");
        await adminAction(reservation.id, "reject", { rejectReason: rejectReason.trim() });
      });
    }
    if (isAdmin && reservation.status === "APPROVED") {
      addAction(actions, "반납 완료", "button button-secondary button-small", () => adminAction(reservation.id, "return"));
      addAction(actions, "노쇼 처리", "button button-quiet button-small", () => adminAction(reservation.id, "no-show"));
    }
    if (isAdmin && reservation.status === "NO_SHOW") {
      addAction(actions, "노쇼 정정", "button button-secondary button-small",
        async () => {
          const correctionReason = window.prompt("노쇼 정정 사유를 입력하세요. (최대 255자)");
          if (correctionReason === null) return;
          const trimmedReason = correctionReason.trim();
          if (!trimmedReason || trimmedReason.length > 255) {
            throw new Error("정정 사유는 공백이 아닌 255자 이내로 입력해야 합니다.");
          }
          await adminAction(reservation.id, "correct-no-show", { correctionReason: trimmedReason });
        });
    }
    if (actions.childElementCount) card.append(actions);
    container.append(card);
  });
}

// 카드 하단 액션 버튼 생성 및 예외 처리 래퍼 연결
function addAction(container, label, className, action) {
  const button = element("button", className, label);
  button.type = "button";
  button.addEventListener("click", () => runAction(action));
  container.append(button);
}

// 관리자 예약 상태 전이 PATCH 요청 및 목록 갱신
async function adminAction(id, action, body) {
  await request(`/api/admin/reservations/${id}/${action}`, {
    method: "PATCH",
    ...(body ? { body: JSON.stringify(body) } : {})
  });
  showNotice(action === "correct-no-show" ? "노쇼가 정정되고 사유가 기록되었습니다." : "예약 상태가 변경되었습니다.");
  await loadAdminReservations();
}

// 비동기 UI 액션 공통 에러 핸들링 래퍼
async function runAction(action) {
  try {
    await action();
  } catch (error) {
    showNotice(error.message, true);
  }
}

// 로그인 후 자원 및 예약 초기 데이터 일괄 로드
async function loadWorkspace() {
  await loadResources();
  await loadMyReservations();
  if (state.user.role === "ADMIN") {
    await Promise.all([loadAdminReservations(), loadAdminResources()]);
  }
}

// 로그인·회원가입·로그아웃·자원 검색 이벤트 리스너 등록
byId("loginForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  try {
    await submitAuth(event.currentTarget, "/api/auth/login");
  } catch (error) {
    showNotice(error.message, true);
  }
});

byId("signupForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  try {
    await submitAuth(event.currentTarget, "/api/auth/signup");
  } catch (error) {
    showNotice(error.message, true);
  }
});

byId("logoutButton").addEventListener("click", () => {
  clearSession();
  showNotice("로그아웃되었습니다.");
});

byId("resourceSearch").addEventListener("submit", async (event) => {
  event.preventDefault();
  try {
    await loadResources();
  } catch (error) {
    showNotice(error.message, true);
  }
});

// 새로고침, 필터 변경 및 관리자 자원 폼 버튼 이벤트 연결
byId("refreshResources").addEventListener("click", () => runAction(loadResources));
byId("refreshMine").addEventListener("click", () => runAction(loadMyReservations));
byId("refreshAdmin").addEventListener("click", () => runAction(loadAdminReservations));
byId("adminReservationStatus").addEventListener("change", () => runAction(loadAdminReservations));
byId("refreshAdminResources").addEventListener("click", () => runAction(loadAdminResources));
byId("addResource").addEventListener("click", beginResourceCreate);
byId("cancelResourceEdit").addEventListener("click", resetResourceForm);
byId("resourceAdminForm").addEventListener("submit", (event) => runAction(() => saveResource(event)));

// 예약 가능 시간 조회 폼 제출 핸들러
byId("availabilityForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  try {
    await loadAvailability(event.currentTarget);
  } catch (error) {
    showNotice(error.message, true);
  }
});

// 예약 신청 폼 제출 및 종료 시각 계산 후 생성 API 호출
byId("bookingForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const start = new Date(form.elements.startTime.value);
  const end = new Date(start.getTime() + state.durationMinutes * 60_000);
  try {
    await request("/api/reservations", {
      method: "POST",
      body: JSON.stringify({
        resourceId: state.selectedResource.id,
        startTime: localDateTimeString(start),
        endTime: localDateTimeString(end),
        purpose: form.elements.purpose.value.trim()
      })
    });
    showNotice("예약 신청이 완료되었습니다.");
    form.reset();
    form.hidden = true;
    await Promise.all([loadMyReservations(), loadResources()]);
    await loadAvailability(byId("availabilityForm"));
  } catch (error) {
    showNotice(error.message, true);
  }
});

// 페이지 새로고침 시 sessionStorage 토큰 기반 사용자 세션 복원
async function restoreSession() {
  if (!state.token) {
    renderSession();
    return;
  }
  try {
    state.user = await request("/api/auth/me");
    renderSession();
    await loadWorkspace();
  } catch (error) {
    clearSession();
    showNotice(error.message, true);
  }
}

renderSession();
restoreSession();
