'use strict';

(() => {
  const form = document.getElementById('signup-form');
  const formError = document.getElementById('form-error');
  const usernameMessage = form.querySelector('.field-error[data-field="username"]');

  document.getElementById('check-username').addEventListener('click', async () => {
    usernameMessage.classList.remove('ok');
    usernameMessage.textContent = '';
    const username = form.username.value;
    try {
      const result = await apiRequest('GET', `/api/members/check-username?username=${encodeURIComponent(username)}`);
      if (result.ok) {
        usernameMessage.textContent = result.data.available ? '사용할 수 있는 아이디입니다.' : '이미 사용 중인 아이디입니다.';
        usernameMessage.classList.toggle('ok', result.data.available);
      } else if (result.status === 400 && result.data) {
        showFieldErrors(form, result.data.errors);
      } else {
        usernameMessage.textContent = '확인하지 못했습니다. 잠시 후 다시 시도해 주세요.';
      }
    } catch (e) {
      usernameMessage.textContent = '서버에 연결할 수 없습니다.';
    }
  });

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    formError.textContent = '';
    showFieldErrors(form, []);
    const button = form.querySelector('button[type="submit"]');
    button.disabled = true;
    try {
      const result = await apiRequest('POST', '/api/auth/signup', {
        username: form.username.value,
        password: form.password.value,
        email: form.email.value,
        nickname: form.nickname.value || null,
      });
      if (result.status === 201) {
        location.href = '/login.html?signup=success';
        return;
      }
      if (result.status === 400 && result.data) {
        showFieldErrors(form, result.data.errors);
      } else if (result.status === 409 && result.data && result.data.code === 'USERNAME_DUPLICATED') {
        showFieldErrors(form, [{ field: 'username', reason: result.data.message }]);
      } else if (result.status === 409 && result.data) {
        // 이메일 중복은 사유를 밝히지 않는 단일 메시지(결정 5).
        formError.textContent = result.data.message;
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
