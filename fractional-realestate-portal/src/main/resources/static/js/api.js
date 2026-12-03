(function (global) {
    'use strict';

    var TOKEN_KEY = 'ps12.token';
    var SESSION_KEY = 'ps12.session';
    var LOGIN_URL = '/login.html';

    var NAV_ITEMS = [
        { label: 'Marketplace', href: '/market/', roles: ['ADMIN', 'BROKER', 'INVESTOR'] },
        { label: 'Broker', href: '/broker/', roles: ['BROKER'] },
        { label: 'Admin', href: '/admin/', roles: ['ADMIN'] },
        { label: 'Wallet', href: '/wallet/', roles: ['INVESTOR'] },
        { label: 'Portfolio', href: '/portfolio/', roles: ['ADMIN', 'BROKER', 'INVESTOR'] }
    ];

    function read(key) {
        try { return global.localStorage.getItem(key); } catch (e) { return null; }
    }

    function write(key, value) {
        try { global.localStorage.setItem(key, value); } catch (e) { return; }
    }

    function remove(key) {
        try { global.localStorage.removeItem(key); } catch (e) { return; }
    }

    function uuid() {
        if (global.crypto && typeof global.crypto.randomUUID === 'function') {
            return global.crypto.randomUUID();
        }
        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
            var r = Math.random() * 16 | 0;
            var v = c === 'x' ? r : (r & 0x3 | 0x8);
            return v.toString(16);
        });
    }

    function getToken() {
        return read(TOKEN_KEY);
    }

    function setToken(token) {
        if (token) { write(TOKEN_KEY, token); } else { remove(TOKEN_KEY); }
    }

    function getSession() {
        var token = getToken();
        var raw = read(SESSION_KEY);
        if (!token || !raw) { return null; }
        try {
            var session = JSON.parse(raw);
            session.token = token;
            return session;
        } catch (e) {
            return null;
        }
    }

    function setSession(login) {
        setToken(login.token);
        write(SESSION_KEY, JSON.stringify({ userId: login.userId, role: login.role, name: login.name }));
    }

    function clearSession() {
        remove(TOKEN_KEY);
        remove(SESSION_KEY);
    }

    function isLoggedIn() {
        return getSession() !== null;
    }

    function hasRole() {
        var session = getSession();
        if (!session) { return false; }
        var roles = Array.prototype.slice.call(arguments);
        return roles.indexOf(session.role) !== -1;
    }

    function redirectToLogin() {
        if (global.location.pathname === LOGIN_URL) { return; }
        var next = global.location.pathname + global.location.search;
        global.location.replace(LOGIN_URL + '?next=' + encodeURIComponent(next));
    }

    function logout() {
        clearSession();
        global.location.replace(LOGIN_URL);
    }

    function requireAuth(roles) {
        var session = getSession();
        if (!session) {
            redirectToLogin();
            return null;
        }
        if (roles && roles.length && roles.indexOf(session.role) === -1) {
            global.location.replace('/');
            return null;
        }
        return session;
    }

    function buildError(status, body) {
        var error = new Error(body && body.message ? body.message : 'Request failed (' + status + ')');
        error.status = status;
        error.code = body && body.code ? body.code : null;
        error.details = body && body.details ? body.details : null;
        error.body = body;
        return error;
    }

    function parseBody(response) {
        return response.text().then(function (text) {
            if (!text) { return null; }
            try { return JSON.parse(text); } catch (e) { return { message: text }; }
        });
    }

    function request(method, url, body, options) {
        var opts = options || {};
        var headers = { 'Accept': 'application/json' };
        var token = getToken();
        if (token && !opts.anonymous) {
            headers['Authorization'] = 'Bearer ' + token;
        }
        if (body !== undefined && body !== null) {
            headers['Content-Type'] = 'application/json';
        }
        if (opts.idempotent || opts.idempotencyKey) {
            headers['Idempotency-Key'] = String(opts.idempotencyKey || uuid()).slice(0, 64);
        }
        if (opts.headers) {
            Object.keys(opts.headers).forEach(function (name) { headers[name] = opts.headers[name]; });
        }
        var init = { method: method, headers: headers };
        if (body !== undefined && body !== null) {
            init.body = JSON.stringify(body);
        }
        return fetch(url, init).then(function (response) {
            return parseBody(response).then(function (data) {
                if (response.ok) { return data; }
                if (response.status === 401 && !opts.anonymous) {
                    clearSession();
                    redirectToLogin();
                }
                throw buildError(response.status, data);
            });
        }, function () {
            throw buildError(0, { code: 'NETWORK_ERROR', message: 'Network error, please check that the server is running' });
        });
    }

    function qs(params) {
        var parts = [];
        Object.keys(params || {}).forEach(function (key) {
            var value = params[key];
            if (value !== undefined && value !== null && value !== '') {
                parts.push(encodeURIComponent(key) + '=' + encodeURIComponent(value));
            }
        });
        return parts.length ? '?' + parts.join('&') : '';
    }

    function param(name) {
        return new URLSearchParams(global.location.search).get(name);
    }

    function esc(value) {
        return String(value === undefined || value === null ? '' : value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function money(value) {
        if (value === undefined || value === null || value === '') { return '-'; }
        return Number(value).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    }

    function formatDate(value) {
        if (!value) { return '-'; }
        return new Date(value).toLocaleString();
    }

    function statusBadge(status) {
        var cls = 'badge-' + String(status || '').toLowerCase().replace(/_/g, '-');
        return '<span class="badge ' + cls + '">' + esc(status) + '</span>';
    }

    function describeError(error) {
        if (!error) { return 'Unexpected error'; }
        var text = error.message || 'Unexpected error';
        if (Array.isArray(error.details) && error.details.length) {
            var parts = error.details.map(function (item) {
                if (typeof item === 'string') { return item; }
                return (item.field ? item.field + ': ' : '') + item.message;
            });
            text += ' (' + parts.join('; ') + ')';
        }
        return text;
    }

    function toast(message, type) {
        var host = document.getElementById('toast-host');
        if (!host) {
            host = document.createElement('div');
            host.id = 'toast-host';
            host.className = 'toast-host';
            document.body.appendChild(host);
        }
        var node = document.createElement('div');
        node.className = 'toast toast-' + (type || 'info');
        node.textContent = message;
        host.appendChild(node);
        setTimeout(function () {
            node.classList.add('toast-hide');
            setTimeout(function () { if (node.parentNode) { node.parentNode.removeChild(node); } }, 300);
        }, 3500);
    }

    function buildNav(target) {
        var element = typeof target === 'string' ? document.getElementById(target) : target;
        if (!element) { return; }
        var session = getSession();
        var path = global.location.pathname;
        var html = '<div class="navbar-inner"><a class="brand" href="/">Fractional<span>Realty</span></a><nav class="nav-links">';
        if (session) {
            NAV_ITEMS.forEach(function (item) {
                if (item.roles.indexOf(session.role) !== -1) {
                    var active = path.indexOf(item.href) === 0 ? ' class="active"' : '';
                    html += '<a href="' + item.href + '"' + active + '>' + item.label + '</a>';
                }
            });
        }
        html += '</nav><div class="nav-user">';
        if (session) {
            html += '<span>' + esc(session.name) + '</span><span class="role-chip">' + esc(session.role) + '</span>'
                + '<button type="button" class="btn btn-outline btn-sm" id="nav-logout">Sign out</button>';
        } else {
            html += '<a class="btn btn-sm" href="' + LOGIN_URL + '">Sign in</a>';
        }
        html += '</div></div>';
        element.className = 'navbar';
        element.innerHTML = html;
        var button = document.getElementById('nav-logout');
        if (button) { button.addEventListener('click', logout); }
    }

    global.api = {
        get: function (url, options) { return request('GET', url, null, options); },
        post: function (url, body, options) { return request('POST', url, body === undefined ? {} : body, options); },
        put: function (url, body, options) { return request('PUT', url, body === undefined ? {} : body, options); },
        patch: function (url, body, options) { return request('PATCH', url, body === undefined ? {} : body, options); },
        delete: function (url, options) { return request('DELETE', url, null, options); },
        setToken: setToken,
        getToken: getToken,
        setSession: setSession,
        getSession: getSession,
        clearSession: clearSession,
        isLoggedIn: isLoggedIn,
        hasRole: hasRole,
        requireAuth: requireAuth,
        logout: logout,
        buildNav: buildNav,
        newKey: uuid,
        qs: qs,
        param: param,
        esc: esc,
        money: money,
        date: formatDate,
        statusBadge: statusBadge,
        describeError: describeError,
        toast: toast
    };
})(window);
