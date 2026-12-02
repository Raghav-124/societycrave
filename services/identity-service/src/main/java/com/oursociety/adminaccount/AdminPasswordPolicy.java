package com.oursociety.adminaccount;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class AdminPasswordPolicy {
    private AdminPasswordPolicy() {}

    static void validate(String password) {
        if (password == null || password.length() < 14 || password.length() > 128
            || password.chars().anyMatch(Character::isWhitespace)
            || password.chars().noneMatch(Character::isUpperCase)
            || password.chars().noneMatch(Character::isLowerCase)
            || password.chars().noneMatch(Character::isDigit)
            || password.chars().noneMatch(character -> !Character.isLetterOrDigit(character))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Password must be 14–128 characters and include upper, lower, numeric and symbol characters");
        }
    }
}
