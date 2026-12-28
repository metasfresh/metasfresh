// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_Send
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_Send extends org.compiere.model.PO implements I_CT_Send, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = 1851022319L;

    /** Standard Constructor */
    public X_CT_Send (final Properties ctx, final int CT_Send_ID, @Nullable final String trxName)
    {
      super (ctx, CT_Send_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_Send (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setAD_PInstance_ID (final int AD_PInstance_ID)
	{
		if (AD_PInstance_ID < 1) 
			set_Value (COLUMNNAME_AD_PInstance_ID, null);
		else 
			set_Value (COLUMNNAME_AD_PInstance_ID, AD_PInstance_ID);
	}

	@Override
	public int getAD_PInstance_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_AD_PInstance_ID);
	}

	@Override
	public void setCT_ExportedAt (final @Nullable java.sql.Timestamp CT_ExportedAt)
	{
		set_Value (COLUMNNAME_CT_ExportedAt, CT_ExportedAt);
	}

	@Override
	public java.sql.Timestamp getCT_ExportedAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_ExportedAt);
	}

	@Override
	public void setCT_FileSend_ID (final int CT_FileSend_ID)
	{
		if (CT_FileSend_ID < 1) 
			set_Value (COLUMNNAME_CT_FileSend_ID, null);
		else 
			set_Value (COLUMNNAME_CT_FileSend_ID, CT_FileSend_ID);
	}

	@Override
	public int getCT_FileSend_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_FileSend_ID);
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
			set_ValueNoCheck (COLUMNNAME_CT_Send_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_Send_ID, CT_Send_ID);
	}

	@Override
	public int getCT_Send_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_Send_ID);
	}

	/** 
	 * CT_SendStatus AD_Reference_ID=542164
	 * Reference name: CT Send Status
	 */
	public static final int CT_SENDSTATUS_AD_Reference_ID=542164;
	/** P = P */
	public static final String CT_SENDSTATUS_P = "P";
	/** S = S */
	public static final String CT_SENDSTATUS_S = "S";
	/** E = E */
	public static final String CT_SENDSTATUS_E = "E";
	/** U = U */
	public static final String CT_SENDSTATUS_U = "U";
	/** R = R */
	public static final String CT_SENDSTATUS_R = "R";
	@Override
	public void setCT_SendStatus (final java.lang.String CT_SendStatus)
	{
		set_Value (COLUMNNAME_CT_SendStatus, CT_SendStatus);
	}

	@Override
	public java.lang.String getCT_SendStatus() 
	{
		return get_ValueAsString(COLUMNNAME_CT_SendStatus);
	}

	@Override
	public void setCT_SlotStart (final @Nullable java.sql.Timestamp CT_SlotStart)
	{
		set_Value (COLUMNNAME_CT_SlotStart, CT_SlotStart);
	}

	@Override
	public java.sql.Timestamp getCT_SlotStart() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_SlotStart);
	}

	@Override
	public void setCT_StopCount (final int CT_StopCount)
	{
		set_Value (COLUMNNAME_CT_StopCount, CT_StopCount);
	}

	@Override
	public int getCT_StopCount() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_StopCount);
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
	public void setDeliveryDate (final @Nullable java.sql.Timestamp DeliveryDate)
	{
		set_Value (COLUMNNAME_DeliveryDate, DeliveryDate);
	}

	@Override
	public java.sql.Timestamp getDeliveryDate() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_DeliveryDate);
	}

	@Override
	public void setDocumentNo (final java.lang.String DocumentNo)
	{
		set_Value (COLUMNNAME_DocumentNo, DocumentNo);
	}

	@Override
	public java.lang.String getDocumentNo() 
	{
		return get_ValueAsString(COLUMNNAME_DocumentNo);
	}

	@Override
	public void setErrorMsg (final @Nullable java.lang.String ErrorMsg)
	{
		set_Value (COLUMNNAME_ErrorMsg, ErrorMsg);
	}

	@Override
	public java.lang.String getErrorMsg() 
	{
		return get_ValueAsString(COLUMNNAME_ErrorMsg);
	}

	@Override
	public void setIsCT_Final (final boolean IsCT_Final)
	{
		set_Value (COLUMNNAME_IsCT_Final, IsCT_Final);
	}

	@Override
	public boolean isCT_Final() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCT_Final);
	}

	@Override
	public void setM_Tour_Instance_ID (final int M_Tour_Instance_ID)
	{
		if (M_Tour_Instance_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Tour_Instance_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Tour_Instance_ID, M_Tour_Instance_ID);
	}

	@Override
	public int getM_Tour_Instance_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Tour_Instance_ID);
	}
}