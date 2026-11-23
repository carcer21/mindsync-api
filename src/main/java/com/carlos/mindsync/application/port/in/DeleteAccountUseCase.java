package com.carlos.mindsync.application.port.in;

import java.util.UUID;

public interface DeleteAccountUseCase {

	// Deletes the user and, with them, every journal entry they own.
	// The password is asked again: a valid token alone is not enough for an action that cannot be undone.
	void delete(UUID userId, String password);
}
