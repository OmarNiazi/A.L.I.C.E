package com.alice.blockchain;

public class DamageReportTransaction extends Transaction {

    private final String  reporterPK;
    private final boolean isDamaged;
    private final String  damageDescription;

    public DamageReportTransaction(String assetId, String reporterPK,
                                    boolean isDamaged, String damageDescription, long timestamp) {
        super(assetId, "DAMAGE_FLAG", timestamp);
        this.reporterPK        = reporterPK;
        this.isDamaged         = isDamaged;
        this.damageDescription = damageDescription;
    }

    @Override
    public String formatPayload() {
        return "DAMAGE_FLAG|" + assetId + "|" + reporterPK + "|" + isDamaged
                + "|" + CryptoUtil.sha256(damageDescription) + "|" + timestamp;
    }

    public String  getReporterPK()        { return reporterPK; }
    public boolean isDamaged()            { return isDamaged; }
    public String  getDamageDescription() { return damageDescription; }
}














