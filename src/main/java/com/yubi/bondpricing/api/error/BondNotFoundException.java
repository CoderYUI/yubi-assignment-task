package com.yubi.bondpricing.api.error;

public class BondNotFoundException extends RuntimeException {
    public BondNotFoundException(String id) {
        super("Bond not found with id: " + id);
    }
}