'use strict';

/**
 * 같은 오리진 API 호출 공통 함수.
 * X-Requested-With 는 Phase 3의 OriginCheckFilter(CSRF 방어)가 요구하는 헤더로, 지금부터 붙여 둔다.
 * 응답 본문은 JSON 이 아닐 수도 있으므로 파싱 실패를 허용한다.
 */
async function apiRequest(method, url, body) {
  const options = {
    method,
    credentials: 'same-origin',
    headers: { 'X-Requested-With': 'XMLHttpRequest' },
  };
  if (body !== undefined) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }
  const response = await fetch(url, options);
  let data = null;
  try {
    data = await response.json();
  } catch (e) {
    data = null;
  }
  return { status: response.status, ok: response.ok, data };
}

/** 서버가 준 필드 오류를 data-field 영역에 textContent 로만 표시한다(XSS 방지). */
function showFieldErrors(form, errors) {
  form.querySelectorAll('.field-error').forEach((el) => {
    el.textContent = '';
    el.classList.remove('ok');
  });
  (errors || []).forEach((error) => {
    const el = form.querySelector(`.field-error[data-field="${CSS.escape(error.field)}"]`);
    if (el && !el.textContent) {
      el.textContent = error.reason;
    }
  });
}
