// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for M_ReturnPickup
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_M_ReturnPickup extends org.compiere.model.PO implements I_M_ReturnPickup, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -887878330L;

    /** Standard Constructor */
    public X_M_ReturnPickup (final Properties ctx, final int M_ReturnPickup_ID, @Nullable final String trxName)
    {
      super (ctx, M_ReturnPickup_ID, trxName);
    }

    /** Load Constructor */
    public X_M_ReturnPickup (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setC_BPartner_Location_ID (final int C_BPartner_Location_ID)
	{
		if (C_BPartner_Location_ID < 1) 
			set_Value (COLUMNNAME_C_BPartner_Location_ID, null);
		else 
			set_Value (COLUMNNAME_C_BPartner_Location_ID, C_BPartner_Location_ID);
	}

	@Override
	public int getC_BPartner_Location_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_BPartner_Location_ID);
	}

	@Override
	public void setCT_DeliveryDate (final @Nullable java.sql.Timestamp CT_DeliveryDate)
	{
		set_Value (COLUMNNAME_CT_DeliveryDate, CT_DeliveryDate);
	}

	@Override
	public java.sql.Timestamp getCT_DeliveryDate() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_DeliveryDate);
	}

	@Override
	public void setCT_LastEventAt (final @Nullable java.sql.Timestamp CT_LastEventAt)
	{
		set_Value (COLUMNNAME_CT_LastEventAt, CT_LastEventAt);
	}

	@Override
	public java.sql.Timestamp getCT_LastEventAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_LastEventAt);
	}

	@Override
	public void setCT_ReEntryFromRunDate (final @Nullable java.sql.Timestamp CT_ReEntryFromRunDate)
	{
		set_Value (COLUMNNAME_CT_ReEntryFromRunDate, CT_ReEntryFromRunDate);
	}

	@Override
	public java.sql.Timestamp getCT_ReEntryFromRunDate() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_ReEntryFromRunDate);
	}

	@Override
	public void setCT_ResultAt (final @Nullable java.sql.Timestamp CT_ResultAt)
	{
		set_Value (COLUMNNAME_CT_ResultAt, CT_ResultAt);
	}

	@Override
	public java.sql.Timestamp getCT_ResultAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_ResultAt);
	}

	@Override
	public void setCT_ResultCode (final int CT_ResultCode)
	{
		set_Value (COLUMNNAME_CT_ResultCode, CT_ResultCode);
	}

	@Override
	public int getCT_ResultCode() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_ResultCode);
	}

	@Override
	public void setCT_RunDate (final @Nullable java.sql.Timestamp CT_RunDate)
	{
		set_Value (COLUMNNAME_CT_RunDate, CT_RunDate);
	}

	@Override
	public java.sql.Timestamp getCT_RunDate() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_RunDate);
	}

	@Override
	public void setCT_Send_ID (final int CT_Send_ID)
	{
		if (CT_Send_ID < 1) 
			set_Value (COLUMNNAME_CT_Send_ID, null);
		else 
			set_Value (COLUMNNAME_CT_Send_ID, CT_Send_ID);
	}

	@Override
	public int getCT_Send_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_Send_ID);
	}

	@Override
	public void setCT_StopKey (final @Nullable java.lang.String CT_StopKey)
	{
		set_Value (COLUMNNAME_CT_StopKey, CT_StopKey);
	}

	@Override
	public java.lang.String getCT_StopKey() 
	{
		return get_ValueAsString(COLUMNNAME_CT_StopKey);
	}

	/** 
	 * CT_TourType AD_Reference_ID=542170
	 * Reference name: TourType
	 */
	public static final int CT_TOURTYPE_AD_Reference_ID=542170;
	/** Night = N */
	public static final String CT_TOURTYPE_Night = "N";
	/** Day = T */
	public static final String CT_TOURTYPE_Day = "T";
	@Override
	public void setCT_TourType (final @Nullable java.lang.String CT_TourType)
	{
		set_Value (COLUMNNAME_CT_TourType, CT_TourType);
	}

	@Override
	public java.lang.String getCT_TourType() 
	{
		return get_ValueAsString(COLUMNNAME_CT_TourType);
	}

	@Override
	public void setC_UOM_ID (final int C_UOM_ID)
	{
		if (C_UOM_ID < 1) 
			set_Value (COLUMNNAME_C_UOM_ID, null);
		else 
			set_Value (COLUMNNAME_C_UOM_ID, C_UOM_ID);
	}

	@Override
	public int getC_UOM_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_UOM_ID);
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
	public void setIsCT_FinalSent (final boolean IsCT_FinalSent)
	{
		set_Value (COLUMNNAME_IsCT_FinalSent, IsCT_FinalSent);
	}

	@Override
	public boolean isCT_FinalSent() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCT_FinalSent);
	}

	@Override
	public void setM_InOutLine_ID (final int M_InOutLine_ID)
	{
		if (M_InOutLine_ID < 1) 
			set_Value (COLUMNNAME_M_InOutLine_ID, null);
		else 
			set_Value (COLUMNNAME_M_InOutLine_ID, M_InOutLine_ID);
	}

	@Override
	public int getM_InOutLine_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_InOutLine_ID);
	}

	@Override
	public void setM_Product_ID (final int M_Product_ID)
	{
		if (M_Product_ID < 1) 
			set_Value (COLUMNNAME_M_Product_ID, null);
		else 
			set_Value (COLUMNNAME_M_Product_ID, M_Product_ID);
	}

	@Override
	public int getM_Product_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Product_ID);
	}

	@Override
	public void setM_ReturnPickup_ID (final int M_ReturnPickup_ID)
	{
		if (M_ReturnPickup_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_ReturnPickup_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_ReturnPickup_ID, M_ReturnPickup_ID);
	}

	@Override
	public int getM_ReturnPickup_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_ReturnPickup_ID);
	}

	@Override
	public void setQty (final BigDecimal Qty)
	{
		set_Value (COLUMNNAME_Qty, Qty);
	}

	@Override
	public BigDecimal getQty() 
	{
		final BigDecimal bd = get_ValueAsBigDecimal(COLUMNNAME_Qty);
		return bd != null ? bd : BigDecimal.ZERO;
	}

	@Override
	public void setReturn_InOut_ID (final int Return_InOut_ID)
	{
		if (Return_InOut_ID < 1) 
			set_Value (COLUMNNAME_Return_InOut_ID, null);
		else 
			set_Value (COLUMNNAME_Return_InOut_ID, Return_InOut_ID);
	}

	@Override
	public int getReturn_InOut_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_Return_InOut_ID);
	}

	/** 
	 * ReturnPickupStatus AD_Reference_ID=542172
	 * Reference name: ReturnPickupStatus
	 */
	public static final int RETURNPICKUPSTATUS_AD_Reference_ID=542172;
	/** Open = O */
	public static final String RETURNPICKUPSTATUS_Open = "O";
	/** Sent = S */
	public static final String RETURNPICKUPSTATUS_Sent = "S";
	/** PickedUp = P */
	public static final String RETURNPICKUPSTATUS_PickedUp = "P";
	/** Received = R */
	public static final String RETURNPICKUPSTATUS_Received = "R";
	/** Cancelled = X */
	public static final String RETURNPICKUPSTATUS_Cancelled = "X";
	@Override
	public void setReturnPickupStatus (final java.lang.String ReturnPickupStatus)
	{
		set_Value (COLUMNNAME_ReturnPickupStatus, ReturnPickupStatus);
	}

	@Override
	public java.lang.String getReturnPickupStatus() 
	{
		return get_ValueAsString(COLUMNNAME_ReturnPickupStatus);
	}
}