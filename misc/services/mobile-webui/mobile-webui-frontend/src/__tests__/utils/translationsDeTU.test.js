import translations_de from '../../utils/translations_de';
import translations_en from '../../utils/translations_en';

// The German texts of the next-TU flow say "TU", not "Kiste"
describe('German texts of the next-TU flow', () => {
  const picking = translations_de.picking;

  it('button', () => expect(picking.nextTU).toBe('Weitere TU'));
  it('busy message', () =>
    expect(picking.nextTUBusy).toBe('Es wird gerade eine TU geöffnet. Bitte gleich nochmal scannen.'));
  it('opened message: short, no packing name or code, in both languages', () => {
    expect(picking.nextTUOpened).toBe('Neue TU geöffnet – noch nichts gebucht');
    expect(translations_en.picking.nextTUOpened).toBe('New TU opened – nothing booked yet');
  });
  it('header line of the open TU', () =>
    expect(translations_de.activities.picking.tuPickingTarget.Current).toBe('Offene TU'));
  it('target buttons for a new LU / TU (feminine; the backend messages of the same keys are updated by migration 5837500)', () => {
    expect(translations_de.activities.picking.pickingTarget.New).toBe('Neue LU');
    expect(translations_de.activities.picking.tuPickingTarget.New).toBe('Neue TU');
  });
  it('no "Kiste" left in the picking texts', () => {
    expect(JSON.stringify(translations_de)).not.toContain('Kiste');
  });
  it('GRAI scan hint: TU is feminine ("eine einzelne TU")', () => {
    expect(translations_de.activities.picking.graiScan.multipleScanned).toContain('eine einzelne TU');
  });
  it('no masculine/neuter article or case form before TU or LU', () => {
    expect(JSON.stringify(translations_de)).not.toMatch(
      /\b(ein|einzelnes|kein|das|Das|neues|Neues|weiteres|Weiteres|offenes|Offenes|aktuelles|einen|einem|keinen|keinem|dem|den) (TU|LU)\b/
    );
  });
});
