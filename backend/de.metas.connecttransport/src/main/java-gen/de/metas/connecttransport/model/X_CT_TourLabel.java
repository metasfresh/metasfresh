// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_TourLabel
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_TourLabel extends org.compiere.model.PO implements I_CT_TourLabel, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = 22595675L;

    /** Standard Constructor */
    public X_CT_TourLabel (final Properties ctx, final int CT_TourLabel_ID, @Nullable final String trxName)
    {
      super (ctx, CT_TourLabel_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_TourLabel (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setC_OrderLine_ID (final int C_OrderLine_ID)
	{
		if (C_OrderLine_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_C_OrderLine_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_C_OrderLine_ID, C_OrderLine_ID);
	}

	@Override
	public int getC_OrderLine_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_OrderLine_ID);
	}

	@Override
	public void setCT_LastPrintedAt (final @Nullable java.sql.Timestamp CT_LastPrintedAt)
	{
		set_Value (COLUMNNAME_CT_LastPrintedAt, CT_LastPrintedAt);
	}

	@Override
	public java.sql.Timestamp getCT_LastPrintedAt() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_LastPrintedAt);
	}

	@Override
	public void setCT_PieceNo (final int CT_PieceNo)
	{
		set_ValueNoCheck (COLUMNNAME_CT_PieceNo, CT_PieceNo);
	}

	@Override
	public int getCT_PieceNo() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_PieceNo);
	}

	@Override
	public void setCT_PrintCount (final int CT_PrintCount)
	{
		set_Value (COLUMNNAME_CT_PrintCount, CT_PrintCount);
	}

	@Override
	public int getCT_PrintCount() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_PrintCount);
	}

	@Override
	public void setCT_TourLabel_ID (final int CT_TourLabel_ID)
	{
		if (CT_TourLabel_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_TourLabel_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_TourLabel_ID, CT_TourLabel_ID);
	}

	@Override
	public int getCT_TourLabel_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_TourLabel_ID);
	}

	@Override
	public void setDocumentNo (final java.lang.String DocumentNo)
	{
		set_ValueNoCheck (COLUMNNAME_DocumentNo, DocumentNo);
	}

	@Override
	public java.lang.String getDocumentNo() 
	{
		return get_ValueAsString(COLUMNNAME_DocumentNo);
	}

	@Override
	public void setM_Delivery_Planning_ID (final int M_Delivery_Planning_ID)
	{
		if (M_Delivery_Planning_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Delivery_Planning_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Delivery_Planning_ID, M_Delivery_Planning_ID);
	}

	@Override
	public int getM_Delivery_Planning_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Delivery_Planning_ID);
	}
}