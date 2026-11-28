package com.nikkssy.library_management.exception;

public class RegistrationIncompleteException extends RuntimeException {

    private final String nextStep; // "EMAIL" or "PHONE"

    public RegistrationIncompleteException(String nextStep) {
        super("Please complete your " + nextStep.toLowerCase() + " verification to continue.");
        this.nextStep = nextStep;
    }

    public String getNextStep() {
        return nextStep;
    }
}