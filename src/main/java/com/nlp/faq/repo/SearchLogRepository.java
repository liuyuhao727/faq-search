package com.nlp.faq.repo;

import com.nlp.faq.domain.SearchLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SearchLogRepository extends JpaRepository<SearchLog, Long> {

    List<SearchLog> findTop20ByOrderByIdDesc();

    @Query("select s.queryText, count(s) from SearchLog s "
            + "where s.queryText is not null group by s.queryText order by count(s) desc")
    List<Object[]> findTopQueries(Pageable pageable);
}
