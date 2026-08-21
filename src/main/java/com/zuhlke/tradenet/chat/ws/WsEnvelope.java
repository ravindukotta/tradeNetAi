package com.zuhlke.tradenet.chat.ws;

import com.fasterxml.jackson.annotation.JsonInclude;

// Hand-rolled wire protocol for the raw WebSocket connection - one envelope shape
// covers every message type so both sides only need one (de)serializer. Unused fields
// are simply null and omitted from the JSON (see @JsonInclude below).
//
// type "send"              client -> server : {to, body, clientMsgId}
// type "ack"                server -> client : {clientMsgId, serverMsgId, createdAt, status: SAVED|DELIVERED}
// type "deliver"             server -> client : {from, to, body, serverMsgId, createdAt}
// type "backfill-request"  client -> server : {conversationWith, sinceMessageId}
// type "backfill-complete"  server -> client : {conversationWith}
// type "error"               server -> client : {error}
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WsEnvelope(
        String type,
        Long to,
        Long from,
        Long conversationWith,
        Long sinceMessageId,
        String body,
        String clientMsgId,
        Long serverMsgId,
        Long createdAt,
        String status,
        String error
) {

    public static WsEnvelope error(String message) {
        return new WsEnvelope("error", null, null, null, null, null, null, null, null, null, message);
    }
}
