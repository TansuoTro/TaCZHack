package com.taczaudit.client.net;

/**
 * C→S：客户端请求服务端把审计快照推给自己（按需拉取，避免持续发包开销）。
 */
public class AuditRequestPacket {
    public AuditRequestPacket() {
    }
}
