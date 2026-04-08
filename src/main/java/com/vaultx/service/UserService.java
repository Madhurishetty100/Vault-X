package com.vaultx.service;

import com.vaultx.dto.RegistrationRequest;
import com.vaultx.entity.User;
import java.util.List;

public interface UserService {

    User register(RegistrationRequest request);

    User getByEmail(String email);

    User getById(Long id);

    List<User> getAllUsers();

    boolean existsByEmail(String email);

    void updatePassword(String email, String rawPassword);
}
