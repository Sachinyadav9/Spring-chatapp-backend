package com.sachin.chatapp.service.implementation;

import com.sachin.chatapp.dto.request.SendMessageRequestDTO;
import com.sachin.chatapp.exception.ChatException;
import com.sachin.chatapp.exception.MessageException;
import com.sachin.chatapp.exception.UserException;
import com.sachin.chatapp.infra.kafka.model.KafkaChatMessage;
import com.sachin.chatapp.infra.kafka.service.KafkaMessagingService;
import com.sachin.chatapp.model.Chat;
import com.sachin.chatapp.model.Message;
import com.sachin.chatapp.model.User;
import com.sachin.chatapp.repository.MessageRepository;
import com.sachin.chatapp.service.ChatService;
import com.sachin.chatapp.service.MessageService;
import com.sachin.chatapp.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private final UserService userService;
    private final ChatService chatService;
    private final MessageRepository messageRepository;
    private final KafkaMessagingService kafkaMessagingService;

    @Override
    @Transactional
    public Message sendMessage(SendMessageRequestDTO req, UUID userId) throws UserException, ChatException {

        User user = userService.findUserById(userId);
        Chat chat = chatService.findChatById(req.chatId());

        Message message = Message.builder()
                .chat(chat)
                .user(user)
                .content(req.content())
                .timeStamp(LocalDateTime.now())
                .readBy(new HashSet<>(Set.of(user.getId())))
                .build();

        chat.getMessages().add(message);

        Message saved = messageRepository.save(message);

        // Kafka fan-out: snapshot the event inside the transaction (recipients
        // are a lazy association), publish only AFTER the DB commit succeeds —
        // a rolled-back insert can never emit a phantom message. When Kafka is
        // disabled this is a no-op and behaviour is unchanged.
        KafkaChatMessage event = kafkaMessagingService.toMessageEvent(saved);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    kafkaMessagingService.publishMessage(event);
                }
            });
        } else {
            kafkaMessagingService.publishMessage(event);
        }

        return saved;
    }

    @Override
    public List<Message> getChatMessages(UUID chatId, User reqUser) throws UserException, ChatException {

        Chat chat = chatService.findChatById(chatId);

        if (!chat.getUsers().contains(reqUser)) {
            throw new UserException("User isn't related to chat " + chatId);
        }

        return messageRepository.findByChat_Id(chat.getId());
    }

    @Override
    public Message findMessageById(UUID messageId) throws MessageException {

        Optional<Message> message = messageRepository.findById(messageId);

        if (message.isPresent()) {
            return message.get();
        }

        throw new MessageException("Message not found " + messageId);
    }

    @Override
    public void deleteMessageById(UUID messageId, User reqUser) throws UserException, MessageException {

        Message message = findMessageById(messageId);

        if (message.getUser().getId().equals(reqUser.getId())) {
            messageRepository.deleteById(messageId);
            return;
        }

        throw new UserException("User is not related to message " + message.getId());
    }

}
