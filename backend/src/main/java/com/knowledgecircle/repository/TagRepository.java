package com.knowledgecircle.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Tag;

/**
 * Database access for tags.
 */
public interface TagRepository extends JpaRepository<Tag, Long> {

    Optional<Tag> findByNormalizedName(String normalizedName);

    /** Every tag with its number of questions, ordered by name. */
    @Query("select t.id as id, t.name as name, count(q.id) as questionCount "
            + "from Tag t left join t.questions q "
            + "group by t.id, t.name order by t.name asc")
    List<TagCount> findAllWithQuestionCount();

    /** Tags whose normalized name contains the given lowercase text. */
    @Query("select t.id as id, t.name as name, count(q.id) as questionCount "
            + "from Tag t left join t.questions q "
            + "where t.normalizedName like concat('%', :query, '%') "
            + "group by t.id, t.name order by t.name asc")
    List<TagCount> searchWithQuestionCount(@Param("query") String query);

    /** Tags that have at least one question, most used first. */
    @Query("select t.id as id, t.name as name, count(q.id) as questionCount "
            + "from Tag t join t.questions q "
            + "group by t.id, t.name order by count(q.id) desc, t.name asc")
    List<TagCount> findPopular(Pageable pageable);

    /** Projection for tag rows with their question count. */
    interface TagCount {
        Long getId();

        String getName();

        Long getQuestionCount();
    }
}
