// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_DepotTimeWindow
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_DepotTimeWindow extends org.compiere.model.PO implements I_CT_DepotTimeWindow, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -1274621444L;

    /** Standard Constructor */
    public X_CT_DepotTimeWindow (final Properties ctx, final int CT_DepotTimeWindow_ID, @Nullable final String trxName)
    {
      super (ctx, CT_DepotTimeWindow_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_DepotTimeWindow (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setCT_DepotTimeWindow_ID (final int CT_DepotTimeWindow_ID)
	{
		if (CT_DepotTimeWindow_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_DepotTimeWindow_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_DepotTimeWindow_ID, CT_DepotTimeWindow_ID);
	}

	@Override
	public int getCT_DepotTimeWindow_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_DepotTimeWindow_ID);
	}

	@Override
	public void setCT_TimeEarliest (final java.sql.Timestamp CT_TimeEarliest)
	{
		set_Value (COLUMNNAME_CT_TimeEarliest, CT_TimeEarliest);
	}

	@Override
	public java.sql.Timestamp getCT_TimeEarliest() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_TimeEarliest);
	}

	@Override
	public void setCT_TimeLatest (final java.sql.Timestamp CT_TimeLatest)
	{
		set_Value (COLUMNNAME_CT_TimeLatest, CT_TimeLatest);
	}

	@Override
	public java.sql.Timestamp getCT_TimeLatest() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_TimeLatest);
	}

	@Override
	public void setM_Tour_ID (final int M_Tour_ID)
	{
		if (M_Tour_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Tour_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Tour_ID, M_Tour_ID);
	}

	@Override
	public int getM_Tour_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Tour_ID);
	}

	@Override
	public void setM_Warehouse_ID (final int M_Warehouse_ID)
	{
		if (M_Warehouse_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Warehouse_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Warehouse_ID, M_Warehouse_ID);
	}

	@Override
	public int getM_Warehouse_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Warehouse_ID);
	}
}