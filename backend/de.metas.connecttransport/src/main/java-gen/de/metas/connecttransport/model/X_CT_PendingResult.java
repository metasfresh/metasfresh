// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_PendingResult
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_PendingResult extends org.compiere.model.PO implements I_CT_PendingResult, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -710286385L;

    /** Standard Constructor */
    public X_CT_PendingResult (final Properties ctx, final int CT_PendingResult_ID, @Nullable final String trxName)
    {
      super (ctx, CT_PendingResult_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_PendingResult (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setCT_PendingResult_ID (final int CT_PendingResult_ID)
	{
		if (CT_PendingResult_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_PendingResult_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_PendingResult_ID, CT_PendingResult_ID);
	}

	@Override
	public int getCT_PendingResult_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_PendingResult_ID);
	}

	@Override
	public void setCT_StopKey (final java.lang.String CT_StopKey)
	{
		set_ValueNoCheck (COLUMNNAME_CT_StopKey, CT_StopKey);
	}

	@Override
	public java.lang.String getCT_StopKey() 
	{
		return get_ValueAsString(COLUMNNAME_CT_StopKey);
	}

	@Override
	public void setCT_Tour_ID (final int CT_Tour_ID)
	{
		throw new IllegalArgumentException ("CT_Tour_ID is virtual column");	}

	@Override
	public int getCT_Tour_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_Tour_ID);
	}

	@Override
	public void setEventPayload (final @Nullable java.lang.String EventPayload)
	{
		set_ValueNoCheck (COLUMNNAME_EventPayload, EventPayload);
	}

	@Override
	public java.lang.String getEventPayload() 
	{
		return get_ValueAsString(COLUMNNAME_EventPayload);
	}

	@Override
	public void setEventTimestamp (final java.sql.Timestamp EventTimestamp)
	{
		set_ValueNoCheck (COLUMNNAME_EventTimestamp, EventTimestamp);
	}

	@Override
	public java.sql.Timestamp getEventTimestamp() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_EventTimestamp);
	}

	@Override
	public void setPdfFileName (final @Nullable java.lang.String PdfFileName)
	{
		set_ValueNoCheck (COLUMNNAME_PdfFileName, PdfFileName);
	}

	@Override
	public java.lang.String getPdfFileName() 
	{
		return get_ValueAsString(COLUMNNAME_PdfFileName);
	}

	@Override
	public void setProcessed (final boolean Processed)
	{
		set_Value (COLUMNNAME_Processed, Processed);
	}

	@Override
	public boolean isProcessed() 
	{
		return get_ValueAsBoolean(COLUMNNAME_Processed);
	}

	@Override
	public void setReceivedAt (final java.sql.Timestamp ReceivedAt)
	{
		set_ValueNoCheck (COLUMNNAME_ReceivedAt, ReceivedAt);
	}

	@Override
	public java.sql.Timestamp getReceivedAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_ReceivedAt);
	}
}