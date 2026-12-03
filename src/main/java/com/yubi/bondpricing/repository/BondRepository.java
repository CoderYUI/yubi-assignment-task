package com.yubi.bondpricing.repository;

import com.yubi.bondpricing.domain.Bond;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class BondRepository {

    private final Map<String, Bond> store = new ConcurrentHashMap<>();

    public Bond save(Bond bond) {
        store.put(bond.id(), bond);
        return bond;
    }

    public Optional<Bond> findById(String id) {
        return Optional.ofNullable(store.get(id));
    }
}