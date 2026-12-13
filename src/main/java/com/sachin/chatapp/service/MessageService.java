package com.sachin.chatapp.service;

import com.sachin.chatapp.dto.request.SendMessageRequestDTO;
import com.sachin.chatapp.exception.ChatException;
import com.sachin.chatapp.exception.MessageException;
import com.sachin.chatapp.exception.UserException;
import com.sachin.chatapp.model.Message;
import com.sachin.chatapp.model.User;

import java.util.List;
import java.util.UUID;

public interface MessageService {

    Message sendMessage(SendMessageRequestDTO req, UUID userId) throws UserException, ChatException;

    List<Message> getChatMessages(UUID chatId, User reqUser) throws UserException, ChatException;

    Message findMessageById(UUID messageId) throws MessageException;

    void deleteMessageById(UUID messageId, User reqUser) throws UserException, MessageException;

}
