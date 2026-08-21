(function () {
    "use strict";

    var main = document.getElementById("main");
    if (!main || !main.dataset.activeWith) {
        // No conversation selected on this page load - nothing to wire up. Scope note:
        // the MVP only maintains a live connection for the currently open conversation,
        // not a background socket for unread-message notifications across all users.
        return;
    }

    var myId = Number(main.dataset.myId);
    var otherUserId = Number(main.dataset.activeWith);

    var messagesEl = document.getElementById("messages");
    var connStatusEl = document.getElementById("connStatus");
    var composerEl = document.getElementById("composer");
    var inputEl = document.getElementById("messageInput");

    // Highest server message id we've rendered for this conversation - used both to
    // dedupe against messages already shown from the initial history fetch, and as the
    // backfill cursor on reconnect (see design.md decision 3: backfill by last-seen id).
    var lastSeenMessageId = 0;
    var seenClientMsgIds = new Set();
    var ws = null;
    var reconnectAttempts = 0;
    var intentionalClose = false;

    function setStatus(text, cssClass) {
        connStatusEl.textContent = text;
        connStatusEl.className = cssClass || "";
    }

    function scrollToBottom() {
        messagesEl.scrollTop = messagesEl.scrollHeight;
    }

    function renderMessage(msg, pending) {
        // msg: {serverMsgId, senderId, body, createdAt, clientMsgId}
        if (msg.clientMsgId && seenClientMsgIds.has(msg.clientMsgId) && !pending) {
            return; // already rendered optimistically when we sent it
        }
        var li = document.createElement("li");
        var isMine = msg.senderId === myId;
        li.className = isMine ? "me" : "them";
        if (msg.clientMsgId) {
            li.dataset.clientMsgId = msg.clientMsgId;
            seenClientMsgIds.add(msg.clientMsgId);
        }

        var bubble = document.createElement("div");
        bubble.className = "bubble";
        // textContent, never innerHTML - message bodies are untrusted user input and
        // must not be interpreted as markup (XSS). See openspec design.md risk list.
        bubble.textContent = msg.body;
        li.appendChild(bubble);

        var meta = document.createElement("div");
        meta.className = "meta";
        meta.textContent = pending ? "Sending..." : formatStatus(msg);
        li.appendChild(meta);

        messagesEl.appendChild(li);
        scrollToBottom();

        if (msg.serverMsgId && msg.serverMsgId > lastSeenMessageId) {
            lastSeenMessageId = msg.serverMsgId;
        }
        return li;
    }

    function formatStatus(msg) {
        var time = msg.createdAt ? new Date(msg.createdAt).toLocaleTimeString() : "";
        if (msg.status) {
            return time + " \u00b7 " + msg.status.toLowerCase();
        }
        return time;
    }

    function loadHistory() {
        return fetch("/api/conversations/" + otherUserId + "/messages?limit=50", {credentials: "same-origin"})
            .then(function (res) {
                if (!res.ok) {
                    throw new Error("Failed to load history: " + res.status);
                }
                return res.json();
            })
            .then(function (history) {
                history.forEach(function (m) {
                    renderMessage({
                        serverMsgId: m.id,
                        senderId: m.senderId,
                        body: m.body,
                        createdAt: m.createdAt
                    }, false);
                });
            });
    }

    function connect() {
        var protocol = location.protocol === "https:" ? "wss:" : "ws:";
        ws = new WebSocket(protocol + "//" + location.host + "/ws/chat");

        ws.onopen = function () {
            reconnectAttempts = 0;
            setStatus("Connected", "connected");
            // A reconnect (not the first connection) may have missed live pushes while
            // the socket was down - backfill anything newer than what we last saw. See
            // openspec design.md decision 3 and the "reconnect without duplicate or
            // lost messages" requirement.
            ws.send(JSON.stringify({
                type: "backfill-request",
                conversationWith: otherUserId,
                sinceMessageId: lastSeenMessageId
            }));
        };

        ws.onmessage = function (event) {
            var envelope = JSON.parse(event.data);
            handleEnvelope(envelope);
        };

        ws.onclose = function () {
            if (intentionalClose) {
                return;
            }
            setStatus("Disconnected - reconnecting...", "disconnected");
            scheduleReconnect();
        };

        ws.onerror = function () {
            // onclose fires after onerror for WebSocket; reconnect is handled there.
        };
    }

    function scheduleReconnect() {
        reconnectAttempts += 1;
        var delayMs = Math.min(1000 * Math.pow(2, reconnectAttempts - 1), 10000);
        setTimeout(connect, delayMs);
    }

    function handleEnvelope(envelope) {
        switch (envelope.type) {
            case "deliver":
                if (envelope.from === otherUserId || envelope.to === otherUserId) {
                    renderMessage({
                        serverMsgId: envelope.serverMsgId,
                        senderId: envelope.from,
                        body: envelope.body,
                        createdAt: envelope.createdAt,
                        clientMsgId: envelope.clientMsgId
                    }, false);
                }
                // A "deliver" for a different conversation (someone else messaging us
                // while this one is open) is intentionally dropped - no unread-badge
                // system in the MVP, documented scope cut.
                break;
            case "ack":
                applyAck(envelope);
                break;
            case "backfill-complete":
                break;
            case "error":
                console.error("Server error:", envelope.error);
                break;
            default:
                console.warn("Unknown envelope type:", envelope.type);
        }
    }

    function applyAck(envelope) {
        var li = messagesEl.querySelector('li[data-client-msg-id="' + cssEscape(envelope.clientMsgId) + '"]');
        if (li) {
            var meta = li.querySelector(".meta");
            if (meta) {
                meta.textContent = formatStatus({createdAt: envelope.createdAt, status: envelope.status});
            }
        }
        if (envelope.serverMsgId && envelope.serverMsgId > lastSeenMessageId) {
            lastSeenMessageId = envelope.serverMsgId;
        }
    }

    function cssEscape(value) {
        return String(value).replace(/["\\]/g, "\\$&");
    }

    function generateClientMsgId() {
        if (window.crypto && window.crypto.randomUUID) {
            return window.crypto.randomUUID();
        }
        return "cid-" + Date.now() + "-" + Math.random().toString(16).slice(2);
    }

    composerEl.addEventListener("submit", function (event) {
        event.preventDefault();
        var body = inputEl.value.trim();
        if (!body || !ws || ws.readyState !== WebSocket.OPEN) {
            return;
        }
        var clientMsgId = generateClientMsgId();
        renderMessage({senderId: myId, body: body, clientMsgId: clientMsgId}, true);
        ws.send(JSON.stringify({
            type: "send",
            to: otherUserId,
            body: body,
            clientMsgId: clientMsgId
        }));
        inputEl.value = "";
    });

    loadHistory().finally(connect);
})();
