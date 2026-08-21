package com.zuhlke.tradenet.chat.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Optional<Message> findBySenderIdAndClientMsgId(Long senderId, String clientMsgId);

    // "before" is nullable: null means "the most recent page". Returned newest-first;
    // MessageService reverses it back to the oldest-first order callers expect.
    @Query("select m from Message m where "
            + "((m.senderId = :userA and m.recipientId = :userB) or (m.senderId = :userB and m.recipientId = :userA)) "
            + "and (:before is null or m.id < :before) "
            + "order by m.id desc")
    List<Message> findConversationPageDesc(@Param("userA") Long userA, @Param("userB") Long userB,
                                            @Param("before") Long before, Pageable pageable);

    @Query("select m from Message m where "
            + "((m.senderId = :userA and m.recipientId = :userB) or (m.senderId = :userB and m.recipientId = :userA)) "
            + "and m.id > :sinceId "
            + "order by m.id asc")
    List<Message> findConversationSince(@Param("userA") Long userA, @Param("userB") Long userB,
                                         @Param("sinceId") Long sinceId);
}
