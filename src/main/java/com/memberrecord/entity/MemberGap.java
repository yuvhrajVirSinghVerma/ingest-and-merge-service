package com.memberrecord.entity;

import com.memberrecord.domain.CareGap;
import com.memberrecord.domain.CareMeasure;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class MemberGap {

    @Enumerated(EnumType.STRING)
    @Column(name = "measure")
    private CareMeasure measure;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private CareGap.Status status;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence")
    private CareGap.Evidence evidence;

    @Column(name = "evidence_date")
    private LocalDate evidenceDate;
}
