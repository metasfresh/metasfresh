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

	private static final long serialVersionUID = 1425628093L;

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
	public void setCT_DriverEMail (final @Nullable java.lang.String CT_DriverEMail)
	{
		set_Value (COLUMNNAME_CT_DriverEMail, CT_DriverEMail);
	}

	@Override
	public java.lang.String getCT_DriverEMail() 
	{
		return get_ValueAsString(COLUMNNAME_CT_DriverEMail);
	}

	@Override
	public void setCT_DriverName (final @Nullable java.lang.String CT_DriverName)
	{
		set_Value (COLUMNNAME_CT_DriverName, CT_DriverName);
	}

	@Override
	public java.lang.String getCT_DriverName() 
	{
		return get_ValueAsString(COLUMNNAME_CT_DriverName);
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
	public void setCT_TourRef (final java.lang.String CT_TourRef)
	{
		set_Value (COLUMNNAME_CT_TourRef, CT_TourRef);
	}

	@Override
	public java.lang.String getCT_TourRef() 
	{
		return get_ValueAsString(COLUMNNAME_CT_TourRef);
	}

	@Override
	public void setCT_TourStart (final @Nullable java.sql.Timestamp CT_TourStart)
	{
		set_Value (COLUMNNAME_CT_TourStart, CT_TourStart);
	}

	@Override
	public java.sql.Timestamp getCT_TourStart() 
	{
		return get_ValueAsTimestamp(COLUMNNAME_CT_TourStart);
	}

	@Override
	public void setM_ShipperTransportation_ID (final int M_ShipperTransportation_ID)
	{
		if (M_ShipperTransportation_ID < 1) 
			set_Value (COLUMNNAME_M_ShipperTransportation_ID, null);
		else 
			set_Value (COLUMNNAME_M_ShipperTransportation_ID, M_ShipperTransportation_ID);
	}

	@Override
	public int getM_ShipperTransportation_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_ShipperTransportation_ID);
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