// Generated Model - DO NOT CHANGE
package org.compiere.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for M_Shipper
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_M_Shipper extends org.compiere.model.PO implements I_M_Shipper, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = 1749117582L;

    /** Standard Constructor */
    public X_M_Shipper (final Properties ctx, final int M_Shipper_ID, @Nullable final String trxName)
    {
      super (ctx, M_Shipper_ID, trxName);
    }

    /** Load Constructor */
    public X_M_Shipper (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
    {
      super (ctx, rs, trxName);
    }


	/** Load Meta Data */
	@Override
	protected org.compiere.model.POInfo initPO(final Properties ctx)
	{
		return org.compiere.model.POInfo.getPOInfo(Table_Name);
	}

	@Override
	public void setC_BPartner_ID (final int C_BPartner_ID)
	{
		if (C_BPartner_ID < 1) 
			set_Value (COLUMNNAME_C_BPartner_ID, null);
		else 
			set_Value (COLUMNNAME_C_BPartner_ID, C_BPartner_ID);
	}

	@Override
	public int getC_BPartner_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_BPartner_ID);
	}

	@Override
	public void setCT_CutOffTime (final java.sql.Timestamp CT_CutOffTime)
	{
		set_Value (COLUMNNAME_CT_CutOffTime, CT_CutOffTime);
	}

	@Override
	public java.sql.Timestamp getCT_CutOffTime() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_CutOffTime);
	}

	@Override
	public void setCT_DeliveryAgreementText (final java.lang.String CT_DeliveryAgreementText)
	{
		set_Value (COLUMNNAME_CT_DeliveryAgreementText, CT_DeliveryAgreementText);
	}

	@Override
	public java.lang.String getCT_DeliveryAgreementText() 
	{
		return get_ValueAsString(COLUMNNAME_CT_DeliveryAgreementText);
	}

	@Override
	public void setCT_FinalSendDeadlineMin (final int CT_FinalSendDeadlineMin)
	{
		set_Value (COLUMNNAME_CT_FinalSendDeadlineMin, CT_FinalSendDeadlineMin);
	}

	@Override
	public int getCT_FinalSendDeadlineMin() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_FinalSendDeadlineMin);
	}

	@Override
	public void setCT_FinalSendDelayMin (final int CT_FinalSendDelayMin)
	{
		set_Value (COLUMNNAME_CT_FinalSendDelayMin, CT_FinalSendDelayMin);
	}

	@Override
	public int getCT_FinalSendDelayMin() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_FinalSendDelayMin);
	}

	@Override
	public void setCT_FinalSendRetryMin (final int CT_FinalSendRetryMin)
	{
		set_Value (COLUMNNAME_CT_FinalSendRetryMin, CT_FinalSendRetryMin);
	}

	@Override
	public int getCT_FinalSendRetryMin() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_FinalSendRetryMin);
	}

	@Override
	public void setCT_SendStartTime (final java.sql.Timestamp CT_SendStartTime)
	{
		set_Value (COLUMNNAME_CT_SendStartTime, CT_SendStartTime);
	}

	@Override
	public java.sql.Timestamp getCT_SendStartTime() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_SendStartTime);
	}

	@Override
	public void setDescription (final @Nullable java.lang.String Description)
	{
		set_Value (COLUMNNAME_Description, Description);
	}

	@Override
	public java.lang.String getDescription() 
	{
		return get_ValueAsString(COLUMNNAME_Description);
	}

	@Override
	public void setInternalName (final @Nullable java.lang.String InternalName)
	{
		set_Value (COLUMNNAME_InternalName, InternalName);
	}

	@Override
	public java.lang.String getInternalName() 
	{
		return get_ValueAsString(COLUMNNAME_InternalName);
	}

	@Override
	public void setIsApiCarrierAdvise (final boolean IsApiCarrierAdvise)
	{
		set_Value (COLUMNNAME_IsApiCarrierAdvise, IsApiCarrierAdvise);
	}

	@Override
	public boolean isApiCarrierAdvise() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsApiCarrierAdvise);
	}

	@Override
	public void setIsCreateDeliveryPlanning (final boolean IsCreateDeliveryPlanning)
	{
		set_Value (COLUMNNAME_IsCreateDeliveryPlanning, IsCreateDeliveryPlanning);
	}

	@Override
	public boolean isCreateDeliveryPlanning() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCreateDeliveryPlanning);
	}

	@Override
	public void setIsCT_Enabled (final boolean IsCT_Enabled)
	{
		set_Value (COLUMNNAME_IsCT_Enabled, IsCT_Enabled);
	}

	@Override
	public boolean isCT_Enabled() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCT_Enabled);
	}

	@Override
	public void setIsDefault (final boolean IsDefault)
	{
		set_Value (COLUMNNAME_IsDefault, IsDefault);
	}

	@Override
	public boolean isDefault() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsDefault);
	}

	@Override
	public void setM_Shipper_ID (final int M_Shipper_ID)
	{
		if (M_Shipper_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Shipper_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Shipper_ID, M_Shipper_ID);
	}

	@Override
	public int getM_Shipper_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Shipper_ID);
	}

	@Override
	public void setName (final java.lang.String Name)
	{
		set_Value (COLUMNNAME_Name, Name);
	}

	@Override
	public java.lang.String getName() 
	{
		return get_ValueAsString(COLUMNNAME_Name);
	}

	@Override
	public void setPickupTimeFrom (final java.sql.Timestamp PickupTimeFrom)
	{
		set_Value (COLUMNNAME_PickupTimeFrom, PickupTimeFrom);
	}

	@Override
	public java.sql.Timestamp getPickupTimeFrom() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_PickupTimeFrom);
	}

	@Override
	public void setPickupTimeTo (final java.sql.Timestamp PickupTimeTo)
	{
		set_Value (COLUMNNAME_PickupTimeTo, PickupTimeTo);
	}

	@Override
	public java.sql.Timestamp getPickupTimeTo() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_PickupTimeTo);
	}

	/** 
	 * PriorityRule AD_Reference_ID=154
	 * Reference name: _PriorityRule
	 */
	public static final int PRIORITYRULE_AD_Reference_ID=154;
	/** High = 3 */
	public static final String PRIORITYRULE_High = "3";
	/** Medium = 5 */
	public static final String PRIORITYRULE_Medium = "5";
	/** Low = 7 */
	public static final String PRIORITYRULE_Low = "7";
	/** Urgent = 1 */
	public static final String PRIORITYRULE_Urgent = "1";
	/** Minor = 9 */
	public static final String PRIORITYRULE_Minor = "9";
	@Override
	public void setPriorityRule (final @Nullable java.lang.String PriorityRule)
	{
		set_Value (COLUMNNAME_PriorityRule, PriorityRule);
	}

	@Override
	public java.lang.String getPriorityRule() 
	{
		return get_ValueAsString(COLUMNNAME_PriorityRule);
	}

	/** 
	 * ShipperGateway AD_Reference_ID=540808
	 * Reference name: ShipperGateway
	 */
	public static final int SHIPPERGATEWAY_AD_Reference_ID=540808;
	/** GO = go */
	public static final String SHIPPERGATEWAY_GO = "go";
	/** Der Kurier = derKurier */
	public static final String SHIPPERGATEWAY_DerKurier = "derKurier";
	/** DHL = dhl */
	public static final String SHIPPERGATEWAY_DHL = "dhl";
	/** DPD = dpd */
	public static final String SHIPPERGATEWAY_DPD = "dpd";
	/** nShift = nshift */
	public static final String SHIPPERGATEWAY_NShift = "nshift";
	@Override
	public void setShipperGateway (final @Nullable java.lang.String ShipperGateway)
	{
		set_Value (COLUMNNAME_ShipperGateway, ShipperGateway);
	}

	@Override
	public java.lang.String getShipperGateway() 
	{
		return get_ValueAsString(COLUMNNAME_ShipperGateway);
	}

	@Override
	public void setTrackingURL (final @Nullable java.lang.String TrackingURL)
	{
		set_Value (COLUMNNAME_TrackingURL, TrackingURL);
	}

	@Override
	public java.lang.String getTrackingURL() 
	{
		return get_ValueAsString(COLUMNNAME_TrackingURL);
	}

	@Override
	public void setValue (final @Nullable java.lang.String Value)
	{
		set_Value (COLUMNNAME_Value, Value);
	}

	@Override
	public java.lang.String getValue() 
	{
		return get_ValueAsString(COLUMNNAME_Value);
	}
}