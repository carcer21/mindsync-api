package com.carlos.mindsync.infrastructure.adapter.in.web;

import jakarta.validation.constraints.NotBlank;

record DeleteAccountRequest(@NotBlank String password) {

	// Never print the raw password.
	@Override
	public String toString() {
		return "DeleteAccountRequest[]";
	}
}
