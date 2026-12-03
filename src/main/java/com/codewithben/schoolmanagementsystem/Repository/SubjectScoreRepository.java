package com.codewithben.schoolmanagementsystem.Repository;

import com.codewithben.schoolmanagementsystem.Entity.SubjectScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubjectScoreRepository extends JpaRepository<SubjectScore, Long> {
    Optional<SubjectScore> findBySubject_SubjectIdAndResults_ResultId(
            String subjectId, Long resultId
    );

    // Batch form of the lookup above: one query for a whole class's scores in a subject.
    List<SubjectScore> findBySubject_SubjectIdAndResults_ResultIdIn(
            String subjectId, List<Long> resultIds
    );

    Optional<SubjectScore> findByStudent_StudentIdAndSubject_SubjectIdAndSemester_SemesterID(
            String studentId, String subjectId, String semesterId
    );

    List<SubjectScore> findBySubject_SubjectIdAndSemester_SemesterIDAndStudent_StudentIdIn(
            String subjectId, String semesterId, List<String> studentIds
    );

    int countByResults_ResultId(Long resultId);

    // All subject scores of several results in one query (used to rebuild term totals).
    List<SubjectScore> findAllByResults_ResultIdIn(List<Long> resultIds);

    // Scores saved without a grade (used once at startup by UngradedScoresBackfill).
    List<SubjectScore> findAllByGradeIsNullAndTotalScoreIsNotNull();
}
