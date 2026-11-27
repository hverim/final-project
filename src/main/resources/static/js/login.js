'use strict';

(() => {
  const form = document.getElementById('login-form');
  const formError = document.getElementById('form-error');
  const notice = document.getElementById('notice');

  if (new URLSearchParams(location.search).get('signup') === 'success') {
    notice.textContent = '가입이 완료되었습니다. 로그인해 주세요.';
    notice.hidden = false;
  }

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    formError.textContent = '';
    const button = form.querySelector('button[type="submit"]');
    button.disabled = true;
    try {
      const result = await apiRequest('POST', '/api/auth/login', {
        username: form.username.value,
        password: form.password.value,
      });
      if (result.ok) {
        // Phase 1은 토큰이 없으므로 성공 사실만 보여준다. Phase 2부터 Access Token 을 받아 보호 API 를 호출한다.
        notice.textContent = `로그인 성공 (회원 번호 ${result.data.memberId})`;
        notice.hidden = false;
        form.reset();
      } else if (result.status === 401) {
        location.href = '/fail.html?error=LOGIN_FAILED';
      } else if (result.status === 400) {
        formError.textContent = '아이디와 비밀번호를 확인해 주세요.';
      } else {
        formError.textContent = '일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.';
      }
    } catch (e) {
      formError.textContent = '서버에 연결할 수 없습니다.';
    } finally {
      button.disabled = false;
    }
  });
})();
