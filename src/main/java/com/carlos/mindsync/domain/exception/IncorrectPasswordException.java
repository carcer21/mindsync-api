package com.carlos.mindsync.domain.exception;

// The user is already authenticated by the token, but the password they typed to confirm an action is wrong.
public class IncorrectPasswordException extends RuntimeException {

	public IncorrectPasswordException() {
		super("incorrect password");
	}
}
