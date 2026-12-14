package com.furkanilematematik.repository;

import com.furkanilematematik.domain.Role;
import com.furkanilematematik.domain.User;
import com.furkanilematematik.domain.UserStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByInviteCode(String inviteCode);

    boolean existsByAdminTrue();

    /** İlk yönetici: öğretmen üyelik ödemeleri onun IBAN'ına yapılır. */
    Optional<User> findFirstByAdminTrueOrderByIdAsc();

    List<User> findByAdminTrue();

    boolean existsByParentInviteCode(String parentInviteCode);

    Optional<User> findByParentInviteCodeAndRole(String parentInviteCode, Role role);

    Optional<User> findByInviteCodeAndRoleAndStatus(String inviteCode, Role role, UserStatus status);

    List<User> findByRoleAndStatusOrderByCreatedAtAsc(Role role, UserStatus status);

    List<User> findByRoleOrderByFullNameAsc(Role role);

    @Query("select s from User s join s.teachers t where t.id = :teacherId order by s.fullName")
    List<User> findStudentsOf(@Param("teacherId") Long teacherId);

    @Query("select t from User s join s.teachers t where s.id = :studentId order by t.fullName")
    List<User> findTeachersOf(@Param("studentId") Long studentId);

    @Query("select count(s) > 0 from User s join s.teachers t where s.id = :studentId and t.id = :teacherId")
    boolean isLinked(@Param("teacherId") Long teacherId, @Param("studentId") Long studentId);

    /** Öğrencinin özel ders veren (takvimi açık) öğretmenleri. */
    @Query("""
            select t from User s join s.teachers t
            where s.id = :studentId and t.givesLessons = true
              and t.status = com.furkanilematematik.domain.UserStatus.ACTIVE
            order by t.fullName""")
    List<User> findLessonTeachersOf(@Param("studentId") Long studentId);

    /** Aynı saate iki talep aynı anda gelirse ikincisi birincinin bitmesini bekler. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
