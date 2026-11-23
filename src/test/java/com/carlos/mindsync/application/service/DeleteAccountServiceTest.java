package com.carlos.mindsync.application.service;

import com.carlos.mindsync.application.port.out.PasswordHasherPort;
import com.carlos.mindsync.application.port.out.UserRepositoryPort;
import com.carlos.mindsync.domain.exception.IncorrectPasswordException;
import com.carlos.mindsync.domain.exception.UserNotFoundException;
import com.carlos.mindsync.domain.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeleteAccountServiceTest {

	private static final String PASSWORD = "s3cret-Passw0rd";
	private static final User ANA = User.register("Ana", "ana@example.com", "hashed-value");

	@Mock
	private UserRepositoryPort users;
	@Mock
	private PasswordHasherPort passwordHasher;
	@InjectMocks
	private DeleteAccountService service;

	@Test
	void delete_withTheRightPassword_removesTheUser() {
		when(users.findById(ANA.id())).thenReturn(Optional.of(ANA));
		when(passwordHasher.matches(PASSWORD, "hashed-value")).thenReturn(true);
		when(users.deleteById(ANA.id())).thenReturn(true);

		assertThatCode(() -> service.delete(ANA.id(), PASSWORD)).doesNotThrowAnyException();

		verify(users).deleteById(ANA.id());
	}

	@Test
	void delete_withAWrongPassword_throws_andDeletesNothing() {
		when(users.findById(ANA.id())).thenReturn(Optional.of(ANA));
		when(passwordHasher.matches("wrong-password", "hashed-value")).thenReturn(false);

		assertThatThrownBy(() -> service.delete(ANA.id(), "wrong-password"))
				.isInstanceOf(IncorrectPasswordException.class);

		verify(users, never()).deleteById(any());
	}

	@Test
	void delete_withANullPassword_throws_withoutCallingTheHasher() {
		when(users.findById(ANA.id())).thenReturn(Optional.of(ANA));

		assertThatThrownBy(() -> service.delete(ANA.id(), null)).isInstanceOf(IncorrectPasswordException.class);

		verifyNoInteractions(passwordHasher);
		verify(users, never()).deleteById(any());
	}

	@Test
	void delete_whenTheUserDoesNotExist_throwsNotFound() {
		when(users.findById(ANA.id())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.delete(ANA.id(), PASSWORD)).isInstanceOf(UserNotFoundException.class);

		verifyNoInteractions(passwordHasher);
		verify(users, never()).deleteById(any());
	}

	// Deleted by a parallel request between the check and the delete.
	@Test
	void delete_whenNothingWasDeleted_throwsNotFound() {
		when(users.findById(ANA.id())).thenReturn(Optional.of(ANA));
		when(passwordHasher.matches(PASSWORD, "hashed-value")).thenReturn(true);
		when(users.deleteById(ANA.id())).thenReturn(false);

		assertThatThrownBy(() -> service.delete(ANA.id(), PASSWORD)).isInstanceOf(UserNotFoundException.class);
	}
}
