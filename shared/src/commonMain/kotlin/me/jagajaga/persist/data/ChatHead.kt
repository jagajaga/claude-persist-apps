package me.jagajaga.persist.data

import kotlinx.serialization.Serializable

/** One line of a chat's task board, for the list of chats (ChatHead in shared/src/protocol.ts). */
@Serializable
data class ChatHead(
    val sessionId: String,
    /** What its main agent, or its first task at work, is doing now. */
    val line: String? = null,
    /** How far that task is through its stages, 0..1. */
    val progress: Float? = null,
    /** The newest question waiting on the owner. */
    val ask: String? = null,
    val askedAt: Long = 0,
) {
    companion object {
        /** Every chat with a question for you, the newest question first. */
        fun asking(heads: Map<String, ChatHead>, sessions: List<SessionInfo>): List<Pair<SessionInfo, ChatHead>> =
            sessions.mapNotNull { s -> heads[s.id]?.takeIf { it.ask != null }?.let { s to it } }.sortedByDescending { it.second.askedAt }
    }
}
