package com.ipdeon.member.domain;

public class DuplicateSocialIdentityException extends RuntimeException {
    public DuplicateSocialIdentityException(Throwable cause) {
        super(cause);
    }
}
