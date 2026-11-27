'use strict';

(() => {
  // URL 의 error 값을 그대로 화면에 쓰지 않는다. 허용 목록에 있는 코드만 정해진 문장으로 바꾼다.
  const MESSAGES = {
    LOGIN_FAILED: '아이디 또는 비밀번호가 올바르지 않습니다.',
  };
  const DEFAULT_MESSAGE = '알 수 없는 오류가 발생했습니다.';

  const code = new URLSearchParams(location.search).get('error');
  const message = Object.prototype.hasOwnProperty.call(MESSAGES, code) ? MESSAGES[code] : DEFAULT_MESSAGE;
  document.getElementById('fail-message').textContent = message;
})();
