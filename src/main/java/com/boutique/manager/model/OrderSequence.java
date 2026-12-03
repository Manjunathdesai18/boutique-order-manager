package com.boutique.manager.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "order_sequences")
public class OrderSequence {

    @Id
    @Column(name = "seq_year")
    private Integer seqYear;

    @Column(nullable = false)
    private Long nextVal = 1L;

    public OrderSequence() {}

    public OrderSequence(Integer seqYear, Long nextVal) {
        this.seqYear = seqYear;
        this.nextVal = nextVal;
    }

    public Integer getSeqYear() { return seqYear; }
    public void setSeqYear(Integer seqYear) { this.seqYear = seqYear; }

    public Long getNextVal() { return nextVal; }
    public void setNextVal(Long nextVal) { this.nextVal = nextVal; }
}
