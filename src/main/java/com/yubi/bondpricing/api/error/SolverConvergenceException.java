package com.yubi.bondpricing.api.error;

public class SolverConvergenceException extends RuntimeException {
    public SolverConvergenceException(String message) {
        super(message);
    }
}