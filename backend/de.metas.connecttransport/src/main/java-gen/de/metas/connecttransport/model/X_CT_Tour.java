// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_Tour
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_Tour extends org.compiere.model.PO implements I_CT_Tour, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -417051144L;

    /** Standard Constructor */
    public X_CT_Tour (final Properties ctx, final int CT_Tour_ID, @Nullable final String trxName)
    {
      super (ctx, CT_Tour_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_Tour (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setCT_Tour_ID (final int CT_Tour_ID)
	{
		if (CT_Tour_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_Tour_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_Tour_ID, CT_Tour_ID);
	}

	@Override
	public int getCT_Tour_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_Tour_ID);
	}

	@Override
	public void setDriverEMail (final @Nullable java.lang.String DriverEMail)
	{
		set_Value (COLUMNNAME_DriverEMail, DriverEMail);
	}

	@Override
	public java.lang.String getDriverEMail() 
	{
		return get_ValueAsString(COLUMNNAME_DriverEMail);
	}

	@Override
	public void setDriverName (final @Nullable java.lang.String DriverName)
	{
		set_Value (COLUMNNAME_DriverName, DriverName);
	}

	@Override
	public java.lang.String getDriverName() 
	{
		return get_ValueAsString(COLUMNNAME_DriverName);
	}

	@Override
	public void setIsFinished (final boolean IsFinished)
	{
		set_Value (COLUMNNAME_IsFinished, IsFinished);
	}

	@Override
	public boolean isFinished() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsFinished);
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

	@Override
	public void setTourRef (final @Nullable java.lang.String TourRef)
	{
		set_Value (COLUMNNAME_TourRef, TourRef);
	}

	@Override
	public java.lang.String getTourRef() 
	{
		return get_ValueAsString(COLUMNNAME_TourRef);
	}

	@Override
	public void setTourStart (final @Nullable java.sql.Timestamp TourStart)
	{
		set_Value (COLUMNNAME_TourStart, TourStart);
	}

	@Override
	public java.sql.Timestamp getTourStart() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_TourStart);
	}
}