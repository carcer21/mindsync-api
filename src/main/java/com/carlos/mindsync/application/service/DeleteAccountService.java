package com.carlos.mindsync.application.service;

import com.carlos.mindsync.application.port.in.DeleteAccountUseCase;
import com.carlos.mindsync.application.port.out.PasswordHasherPort;
import com.carlos.mindsync.application.port.out.UserRepositoryPort;
import com.carlos.mindsync.domain.exception.IncorrectPasswordException;
import com.carlos.mindsync.domain.exception.UserNotFoundException;
import com.carlos.mindsync.domain.model.User;

import java.util.UUID;

public class DeleteAccountService implements DeleteAccountUseCase {

	private final UserRepositoryPort users;
	private final PasswordHasherPort passwordHasher;

	public DeleteAccountService(UserRepositoryPort users, PasswordHasherPort passwordHasher) {
		this.users = users;
		this.passwordHasher = passwordHasher;
	}

	@Override
	public void delete(UUID userId, String password) {
		User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
		if (password == null || !passwordHasher.matches(password, user.passwordHash())) {
			throw new IncorrectPasswordException();
		}
		if (!users.deleteById(userId)) {
			throw new UserNotFoundException();
		}
	}
}
