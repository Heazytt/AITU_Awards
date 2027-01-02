package com.github.yakupovdev.aituawards.model.entity;

import com.github.yakupovdev.aituawards.model.enums.EmploymentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;

@Entity
@Table(name = "applicant_profiles")
@Getter
@Setter
@NoArgsConstructor
public class ApplicantProfile extends UpdatableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "full_name")
    private String fullName;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(length = 32)
    private String phone;

    @Column(name = "corporate_email", length = 320)
    private String corporateEmail;

    @Column
    private String department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "position_id")
    private Dictionary position;

    @Column(name = "position_appointed_at")
    private LocalDate positionAppointedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", length = 32)
    private EmploymentType employmentType;

    @Column(name = "aitu_tenure_started_at")
    private LocalDate aituTenureStartedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode education;

    @Column(name = "academic_degree")
    private String academicDegree;

    @Column(name = "academic_title")
    private String academicTitle;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "taught_disciplines", columnDefinition = "jsonb")
    private JsonNode taughtDisciplines;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode awards;
}
