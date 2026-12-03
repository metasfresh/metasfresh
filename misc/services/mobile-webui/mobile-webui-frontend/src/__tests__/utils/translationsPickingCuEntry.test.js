import translations_de from '../../utils/translations_de';
import translations_en from '../../utils/translations_en';

// Texts of the CU quantity entry: scan prompt, booking message, Pick button, opened-TU message
describe('picking CU entry texts: scan prompt, booking message, Pick button', () => {
  const de = translations_de.activities.picking;
  const en = translations_en.activities.picking;

  it('scan prompts', () => {
    expect(de.scanTU).toBe('TU scannen');
    expect(en.scanTU).toBe('Scan TU');
    expect(de.scanPackLabel).toBe('Packetikett scannen');
    expect(en.scanPackLabel).toBe('Scan pack label');
  });
  it('picked row of the quantity window', () => {
    expect(de.pickedOfTarget).toBe('Ist');
    expect(en.pickedOfTarget).toBe('Picked');
  });
  it('confirm button', () => {
    expect(de.confirmPick).toBe('Picken');
    expect(en.confirmPick).toBe('Pick');
    expect(de.confirmDone).toBe('OK');
  });
  it('booking message', () => {
    expect(de.bookedToast).toBe('%(qtyBooked)s gebucht · Ist %(picked)s');
    expect(en.bookedToast).toBe('%(qtyBooked)s booked · picked %(picked)s');
  });
  it('opened TU message says nothing is booked yet', () => {
    expect(translations_de.picking.nextTUOpened).toBe('Neues TU geöffnet – noch nichts gebucht');
    expect(translations_en.picking.nextTUOpened).toBe('New TU opened – nothing booked yet');
  });
});
