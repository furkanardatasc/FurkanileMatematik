package com.furkanilematematik.repository;

import com.furkanilematematik.domain.PracticeTest;
import com.furkanilematematik.domain.PracticeTestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PracticeTestRepository extends JpaRepository<PracticeTest, Long> {

    List<PracticeTest> findTop10ByStudentIdOrderByCreatedAtDesc(Long studentId);

    /** Bir sorudan oluşturulan en son bitmiş "soruya özel test". */
    Optional<PracticeTest> findFirstBySourceQuestionIdAndStatusOrderByFinishedAtDesc(Long questionId, PracticeTestStatus status);

    /** Haftalık özet için. */
    List<PracticeTest> findByStudentIdAndStatusAndFinishedAtAfter(Long studentId, PracticeTestStatus status, Instant after);

    // ---------- Soru silinince: o soruyu (ya da benzerlerini) içeren testler düzeltilir ----------

    /** Bu soruyu ya da ondan üretilen benzer soruları içeren testler. */
    @Query(value = """
            select distinct i.test_id from practice_test_items i
            join review_items r on r.id = i.review_item_id
            left join generated_questions g on g.id = r.generated_question_id
            where r.question_id = :questionId or g.source_question_id = :questionId""", nativeQuery = true)
    List<Long> findIdsContainingQuestion(@Param("questionId") Long questionId);

    /** Kalan soruları 1, 2, 3… diye yeniden numaralar: önce eksi sayılara (benzersizlik bozulmasın)… */
    @Modifying
    @Query(value = """
            update practice_test_items i set position = -r.rn
            from (select id, row_number() over (partition by test_id order by position) as rn
                  from practice_test_items where test_id in (:ids)) r
            where i.id = r.id""", nativeQuery = true)
    int renumberItemsNegative(@Param("ids") Collection<Long> testIds);

    /** …sonra artıya. */
    @Modifying
    @Query(value = "update practice_test_items set position = -position where test_id in (:ids) and position < 0",
            nativeQuery = true)
    int renumberItemsPositive(@Param("ids") Collection<Long> testIds);

    /** Soru sayısını (ve bitmiş testte doğru sayısını) kalan sorulara göre düzeltir. */
    @Modifying
    @Query(value = """
            update practice_tests t
            set total_count = (select count(*) from practice_test_items i where i.test_id = t.id),
                correct_count = case when t.correct_count is null then null
                    else (select count(*) from practice_test_items i
                          where i.test_id = t.id and i.result = 'CORRECT') end
            where t.id in (:ids)""", nativeQuery = true)
    int recount(@Param("ids") Collection<Long> testIds);

    /** Hiç sorusu kalmayan testler silinir. */
    @Modifying
    @Query(value = """
            delete from practice_tests t
            where t.id in (:ids)
              and not exists (select 1 from practice_test_items i where i.test_id = t.id)""", nativeQuery = true)
    int deleteEmpty(@Param("ids") Collection<Long> testIds);
}
