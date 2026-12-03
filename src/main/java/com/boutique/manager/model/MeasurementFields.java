package com.boutique.manager.model;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

@MappedSuperclass
public abstract class MeasurementFields {

    private Double bust;
    private Double waist;
    private Double hip;
    private Double shoulder;
    private Double sleeveLength;
    private Double armhole;
    private Double blouseLength;
    private Double kurtiLength;

    // Expanded blouse-fit & lower-body measurements
    private Double frontNeckDepth;
    private Double backNeckDepth;
    private Double apexPoint;
    private Double blouseWaist;
    private Double waistToKnee;
    private Double salwarLength;
    private Double palazzoLength;
    private Double bottomRound;
    private Double lehengaLength;

    @Column(length = 500)
    private String notes;

    public void copyMeasurementsFrom(MeasurementFields source) {
        if (source == null) return;
        this.bust = source.getBust();
        this.waist = source.getWaist();
        this.hip = source.getHip();
        this.shoulder = source.getShoulder();
        this.sleeveLength = source.getSleeveLength();
        this.armhole = source.getArmhole();
        this.blouseLength = source.getBlouseLength();
        this.kurtiLength = source.getKurtiLength();
        this.frontNeckDepth = source.getFrontNeckDepth();
        this.backNeckDepth = source.getBackNeckDepth();
        this.apexPoint = source.getApexPoint();
        this.blouseWaist = source.getBlouseWaist();
        this.waistToKnee = source.getWaistToKnee();
        this.salwarLength = source.getSalwarLength();
        this.palazzoLength = source.getPalazzoLength();
        this.bottomRound = source.getBottomRound();
        this.lehengaLength = source.getLehengaLength();
        this.notes = source.getNotes();
    }

    public Double getBust() { return bust; }
    public void setBust(Double bust) { this.bust = bust; }

    public Double getWaist() { return waist; }
    public void setWaist(Double waist) { this.waist = waist; }

    public Double getHip() { return hip; }
    public void setHip(Double hip) { this.hip = hip; }

    public Double getShoulder() { return shoulder; }
    public void setShoulder(Double shoulder) { this.shoulder = shoulder; }

    public Double getSleeveLength() { return sleeveLength; }
    public void setSleeveLength(Double sleeveLength) { this.sleeveLength = sleeveLength; }

    public Double getArmhole() { return armhole; }
    public void setArmhole(Double armhole) { this.armhole = armhole; }

    public Double getBlouseLength() { return blouseLength; }
    public void setBlouseLength(Double blouseLength) { this.blouseLength = blouseLength; }

    public Double getKurtiLength() { return kurtiLength; }
    public void setKurtiLength(Double kurtiLength) { this.kurtiLength = kurtiLength; }

    public Double getFrontNeckDepth() { return frontNeckDepth; }
    public void setFrontNeckDepth(Double frontNeckDepth) { this.frontNeckDepth = frontNeckDepth; }

    public Double getBackNeckDepth() { return backNeckDepth; }
    public void setBackNeckDepth(Double backNeckDepth) { this.backNeckDepth = backNeckDepth; }

    public Double getApexPoint() { return apexPoint; }
    public void setApexPoint(Double apexPoint) { this.apexPoint = apexPoint; }

    public Double getBlouseWaist() { return blouseWaist; }
    public void setBlouseWaist(Double blouseWaist) { this.blouseWaist = blouseWaist; }

    public Double getWaistToKnee() { return waistToKnee; }
    public void setWaistToKnee(Double waistToKnee) { this.waistToKnee = waistToKnee; }

    public Double getSalwarLength() { return salwarLength; }
    public void setSalwarLength(Double salwarLength) { this.salwarLength = salwarLength; }

    public Double getPalazzoLength() { return palazzoLength; }
    public void setPalazzoLength(Double palazzoLength) { this.palazzoLength = palazzoLength; }

    public Double getBottomRound() { return bottomRound; }
    public void setBottomRound(Double bottomRound) { this.bottomRound = bottomRound; }

    public Double getLehengaLength() { return lehengaLength; }
    public void setLehengaLength(Double lehengaLength) { this.lehengaLength = lehengaLength; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
