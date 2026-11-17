package com.example.leaveplatform.leave;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, Long> {

    Optional<LeaveType> findByCodeAndActiveTrue(String code);

    /**
     * The kinds of leave a person may ask for today, in the order a form lists
     * them. A closed type is left out rather than shown greyed, so a screen does
     * not offer a choice the service would refuse.
     */
    List<LeaveType> findByActiveTrueOrderByCodeAsc();

    /**
     * Every type, closed ones included: the office maintaining them has to see
     * the whole list, and a closed type still owns requests and balances.
     */
    List<LeaveType> findAllByOrderByCodeAsc();

    Optional<LeaveType> findByCode(String code);

    boolean existsByCode(String code);
}
