package com.nlp.faq.repo;

import com.nlp.faq.domain.Faq;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FaqRepository extends JpaRepository<Faq, Long> {

    Optional<Faq> findByCode(String code);

    boolean existsByCode(String code);

    List<Faq> findByEnabledTrueOrderByIdAsc();

    List<Faq> findByQuestionContainingIgnoreCaseOrAnswerContainingIgnoreCase(String q1, String q2);
}
