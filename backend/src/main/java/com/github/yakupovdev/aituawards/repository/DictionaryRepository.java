package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DictionaryRepository extends JpaRepository<Dictionary, UUID> {

    Optional<Dictionary> findByTypeAndCodeAndDeletedFalse(DictionaryType type, String code);

    List<Dictionary> findAllByTypeAndDeletedFalseOrderBySortOrderAscCodeAscIdAsc(DictionaryType type);
}
