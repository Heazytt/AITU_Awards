package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DictionaryRepository extends JpaRepository<Dictionary, UUID> {
}
