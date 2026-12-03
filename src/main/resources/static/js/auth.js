/**
 * 顶栏登录态渲染。四个页面共用：未登录显示「管理员登录」，已登录显示用户名与「退出」。
 * 状态从 /api/auth/status 读，不依赖服务端模板变量，页面可以静态缓存。
 */
(function () {
    'use strict';

    function esc(text) {
        return String(text == null ? '' : text)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    async function render() {
        const slot = document.getElementById('auth-slot');
        if (!slot) {
            return;
        }

        let state;
        try {
            const resp = await fetch('/api/auth/status', { headers: { 'Accept': 'application/json' } });
            state = await resp.json();
        } catch (err) {
            // 接口不可用时给一个最保守的入口，不影响其他功能
            slot.innerHTML = '<a class="auth-entry" href="/login">管理员登录</a>';
            return;
        }

        if (!state.authEnabled) {
            slot.innerHTML = '<a class="auth-entry" href="/admin">管理端</a>';
            return;
        }

        if (state.loggedIn) {
            slot.innerHTML =
                '<span class="auth-chip">' + esc(state.user) + '</span>' +
                '<button type="button" class="auth-link" id="auth-logout">退出</button>';
            const btn = document.getElementById('auth-logout');
            if (btn) {
                btn.addEventListener('click', async function () {
                    try {
                        await fetch('/api/auth/logout', { method: 'POST' });
                    } catch (ignored) {
                    }
                    location.href = '/';
                });
            }
        } else {
            slot.innerHTML = '<a class="auth-entry" href="/login">管理员登录</a>';
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', render);
    } else {
        render();
    }
})();
