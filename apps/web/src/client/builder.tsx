import type { Block, Format, Library, MovementItem, Score, Workout } from './models';
import { Field } from './ui';
import { useLocale } from './locale';
import { formatScores, measureFields, newBlock } from './workouts';

export function WorkoutBuilder({ workout, onChange, library }: { workout: Workout; onChange: (value: Workout) => void; library: Library }) {
  const { t } = useLocale();
  function update(index: number, block: Block) { onChange({ ...workout, blocks: workout.blocks.map((entry, position) => position === index ? block : entry) }); }
  function move(index: number, direction: number) {
    const blocks = [...workout.blocks]; const target = index + direction;
    if (target < 0 || target >= blocks.length) return;
    [blocks[index], blocks[target]] = [blocks[target]!, blocks[index]!]; onChange({ ...workout, blocks });
  }
  return <section className="builder" aria-label={t('Visual workout builder', 'Constructor visual de entrenamiento')}><div className="section-heading"><h3>{t('The prescription', 'La prescripción')}</h3><span className="badge">{workout.blocks.length} {t('blocks', 'bloques')}</span></div>
    <Field label={t('Workout name', 'Nombre de la prescripción')}><input value={workout.name} maxLength={100} required onChange={event => onChange({ ...workout, name: event.target.value })} /></Field>
    {workout.blocks.map((block, index) => <div className="builder-block" key={index}><header className="block-header"><h3>{t('Block', 'Bloque')} {index + 1}</h3><div className="row-actions"><button type="button" disabled={index === 0} aria-label={t(`Move block ${index + 1} up`, `Subir bloque ${index + 1}`)} onClick={() => move(index, -1)}>↑</button><button type="button" disabled={index === workout.blocks.length - 1} aria-label={t(`Move block ${index + 1} down`, `Bajar bloque ${index + 1}`)} onClick={() => move(index, 1)}>↓</button><button type="button" className="danger" disabled={workout.blocks.length === 1} onClick={() => onChange({ ...workout, blocks: workout.blocks.filter((_, position) => position !== index) })}>{t('Remove block', 'Quitar bloque')}</button></div></header>
      <BlockEditor block={block} library={library} onChange={value => update(index, value)} index={index} />
    </div>)}<button type="button" disabled={workout.blocks.length >= 50} onClick={() => onChange({ ...workout, blocks: [...workout.blocks, newBlock()] })}>＋ {t('Add block', 'Añadir bloque')}</button>
  </section>;
}
function BlockEditor({ block, onChange, library, index }: { block: Block; onChange: (value: Block) => void; library: Library; index: number }) {
  const { t } = useLocale();
  const roundsRequired = ['EMOM', 'INTERVALS', 'TABATA'].includes(block.format) || ['LOAD_SETS', 'EACH_ROUND_REPS', 'EACH_ROUND_TIME'].includes(block.scoreType);
  function patch(value: Partial<Block>) { onChange({ ...block, ...value }); }
  function changeFormat(format: Format) {
    const defaults = newBlock(format);
    onChange({ ...defaults, label: block.label, note: block.note, items: block.items });
  }
  return <><div className="form-grid">
    <Field label={t('Format', 'Formato')}><select value={block.format} aria-label={t(`Block ${index + 1} format`, `Formato del bloque ${index + 1}`)} onChange={event => changeFormat(event.target.value as Format)}>{Object.keys(formatScores).map(format => <option key={format} value={format}>{format.replaceAll('_', ' ')}</option>)}</select></Field>
    <Field label={t('Scoring', 'Puntuación')}><select value={block.scoreType} onChange={event => { const scoreType = event.target.value as Score; patch({ scoreType, ...(scoreType === 'TIME_OR_REPS' && !block.timeCapSec ? { timeCapSec: 600 } : {}), ...(['LOAD_SETS', 'EACH_ROUND_REPS', 'EACH_ROUND_TIME'].includes(scoreType) && !block.rounds ? { rounds: 5 } : {}), ...(block.format === 'AMRAP' && scoreType !== 'ROUNDS_REPS' ? { repScheme: null } : {}) }); }}>{formatScores[block.format].map(score => <option key={score} value={score}>{score.replaceAll('_', ' ')}</option>)}</select></Field>
    <NumberField label={t('Rounds', 'Rondas')} value={block.rounds} required={roundsRequired} max={1000} onChange={rounds => patch({ rounds })} />
    {block.format === 'AMRAP' && <NumberField label={t('Duration (seconds)', 'Duración (segundos)')} value={block.durationSec} required onChange={durationSec => patch({ durationSec })} />}
    {block.format === 'FOR_TIME' && <NumberField label={t('Time cap (seconds)', 'Tiempo límite (segundos)')} value={block.timeCapSec} required={block.scoreType === 'TIME_OR_REPS'} onChange={timeCapSec => patch({ timeCapSec })} />}
    {['EMOM', 'TABATA', 'INTERVALS'].includes(block.format) && <><NumberField label={t('Interval (seconds)', 'Intervalo (segundos)')} value={block.intervalSec} onChange={intervalSec => patch({ intervalSec })} /><NumberField label={t('Rest (seconds)', 'Descanso (segundos)')} value={block.restBetweenRoundsSec} min={0} onChange={restBetweenRoundsSec => patch({ restBetweenRoundsSec })} /></>}
    <Field label={t('Block label (optional)', 'Etiqueta del bloque (opcional)')}><input value={block.label ?? ''} maxLength={100} onChange={event => patch({ label: event.target.value || null })} /></Field>
    {(block.format === 'FOR_TIME' || (block.format === 'AMRAP' && block.scoreType === 'ROUNDS_REPS')) && <Field label={t('Rep scheme (optional)', 'Esquema de repeticiones (opcional)')} hint={block.format === 'AMRAP' ? t('Ladder: list every round, e.g. 3, 6, 9, 12, 15, 18. Score = completed rounds + reps into the next.', 'Escalera: escribe cada ronda, p. ej. 3, 6, 9, 12, 15, 18. Resultado = rondas completas + repeticiones de la siguiente.') : '21, 15, 9'}><input defaultValue={block.repScheme?.join(', ')} pattern="[0-9 ,]*" onChange={event => {
      const parts = event.target.value.trim() ? event.target.value.split(',').map(value => Number(value.trim())) : [];
      const valid = parts.length <= 1000 && parts.every(value => Number.isInteger(value) && value > 0);
      event.target.setCustomValidity(valid ? '' : t('Use comma-separated positive repetitions.', 'Usa repeticiones positivas separadas por comas.'));
      if (valid) patch({ repScheme: parts.length ? parts : null, ...(parts.length && block.rounds != null && block.rounds !== parts.length ? { rounds: null } : {}) });
    }} /></Field>}
  </div><div className="movement-list">{block.items.map((item, itemIndex) => <MovementRow key={itemIndex} item={item} block={block} library={library} number={itemIndex + 1}
    onChange={value => patch({ items: block.items.map((entry, position) => position === itemIndex ? value : entry) })}
    onRemove={() => patch({ items: block.items.filter((_, position) => position !== itemIndex) })}
    onMove={direction => { const items = [...block.items]; const target = itemIndex + direction; if (target < 0 || target >= items.length) return; [items[itemIndex], items[target]] = [items[target]!, items[itemIndex]!]; patch({ items }); }}
    first={itemIndex === 0} last={itemIndex === block.items.length - 1} />)}</div>
    <button type="button" disabled={block.items.length >= 100} onClick={() => patch({ items: [...block.items, { movement: 'air_squat', reps: 10 }] })}>＋ {t('Add movement', 'Añadir movimiento')}</button>
    <Field label={t('Coaching notes', 'Notas del entrenador')}><textarea value={block.note ?? ''} maxLength={2000} rows={2} onChange={event => patch({ note: event.target.value || null })} /></Field>
  </>;
}
function NumberField({ label, value, onChange, required = false, min = 1, max = 359999, step = 1 }: { label: string; value?: number | null | undefined; onChange: (value: number | null) => void; required?: boolean; min?: number; max?: number; step?: number }) {
  return <Field label={label}><input type="number" value={value ?? ''} min={min} max={max} step={step} required={required} onChange={event => onChange(event.target.value === '' ? null : Number(event.target.value))} /></Field>;
}
function MovementRow({ item, block, library, number, onChange, onRemove, onMove, first, last }: { item: MovementItem; block: Block; library: Library; number: number; onChange: (item: MovementItem) => void; onRemove: () => void; onMove: (direction: number) => void; first: boolean; last: boolean }) {
  const { t, language } = useLocale(); const movement = library.movements.find(entry => entry.key === item.movement);
  const measure = movement?.measure ?? 'REPS'; const field = measureFields[measure];
  const measureLabel = { REPS: t('Repetitions', 'Repeticiones'), DISTANCE: t('Distance (m)', 'Distancia (m)'), CALORIES: t('Calories', 'Calorías'), TIME: t('Duration (seconds)', 'Duración (segundos)') }[measure];
  const load = item.rxLoadKg ? 'rx' : item.relativeLoad ? 'relative' : 'none';
  function patch(value: Partial<MovementItem>) { onChange({ ...item, ...value }); }
  return <div className="movement-row"><div className="movement-number">{number.toString().padStart(2, '0')}</div><div className="movement-fields"><div className="form-grid">
    <Field label={t('Movement', 'Movimiento')}><select value={item.movement} onChange={event => onChange({ movement: event.target.value, note: item.note })}>{library.movements.map(entry => <option value={entry.key} key={entry.key}>{language === 'es' ? entry.nameEs : entry.nameEn}</option>)}</select></Field>
    <NumberField label={measureLabel} value={item[field]} max={field === 'reps' ? 100000 : 359999} step={field === 'distanceM' ? 0.1 : 1} min={field === 'distanceM' ? 0.1 : 1}
      required={measure === 'REPS' && !block.repScheme?.length && ((block.scoreType === 'ROUNDS_REPS' && block.format !== 'DEATH_BY') || block.scoreType === 'LOAD_SETS')}
      onChange={value => patch({ [field]: value })} />
    {movement?.category === 'WEIGHTLIFTING' && <Field label={t('Load prescription', 'Prescripción de carga')}><select value={load} onChange={event => patch(event.target.value === 'rx' ? { rxLoadKg: { male: 40, female: 30 }, relativeLoad: null } : event.target.value === 'relative' ? { rxLoadKg: null, relativeLoad: { of: item.movement, factor: 0.7 } } : { rxLoadKg: null, relativeLoad: null })}><option value="none">{t('No prescribed load', 'Sin carga prescrita')}</option><option value="rx">{t('Rx load (kg)', 'Carga Rx (kg)')}</option><option value="relative">{t('Relative load', 'Carga relativa')}</option></select></Field>}
    {item.rxLoadKg && <><NumberField label={t('Male load (kg)', 'Carga masculina (kg)')} value={item.rxLoadKg.male} step={0.1} min={0.1} required onChange={value => patch({ rxLoadKg: { male: value ?? 0, female: item.rxLoadKg!.female } })} /><NumberField label={t('Female load (kg)', 'Carga femenina (kg)')} value={item.rxLoadKg.female} step={0.1} min={0.1} required onChange={value => patch({ rxLoadKg: { male: item.rxLoadKg!.male, female: value ?? 0 } })} /></>}
    {item.relativeLoad && <><Field label={t('Relative to movement', 'Relativa al movimiento')}><input value={item.relativeLoad.of} required maxLength={100} onChange={event => patch({ relativeLoad: { ...item.relativeLoad!, of: event.target.value } })} /></Field><NumberField label={t('Load factor (0.7 = 70%)', 'Factor de carga (0.7 = 70%)')} value={item.relativeLoad.factor} min={0.01} max={10} step={0.01} required onChange={value => patch({ relativeLoad: { ...item.relativeLoad!, factor: value ?? 0 } })} /></>}
    {item.movement.includes('box') && <><label className="check"><input type="checkbox" checked={Boolean(item.rxBoxCm)} onChange={event => patch({ rxBoxCm: event.target.checked ? { male: 60, female: 50 } : null })} />{t('Prescribe box height', 'Prescribir altura del cajón')}</label>{item.rxBoxCm && <><NumberField label={t('Male box height (cm)', 'Altura masculina (cm)')} value={item.rxBoxCm.male} step={0.1} min={0.1} required onChange={value => patch({ rxBoxCm: { male: value ?? 0, female: item.rxBoxCm!.female } })} /><NumberField label={t('Female box height (cm)', 'Altura femenina (cm)')} value={item.rxBoxCm.female} step={0.1} min={0.1} required onChange={value => patch({ rxBoxCm: { male: item.rxBoxCm!.male, female: value ?? 0 } })} /></>}</>}
    <Field label={t('Movement note (optional)', 'Nota del movimiento (opcional)')}><input value={item.note ?? ''} maxLength={2000} onChange={event => patch({ note: event.target.value || null })} /></Field>
  </div></div><div className="movement-actions"><button type="button" disabled={first} aria-label={t(`Move movement ${number} up`, `Subir movimiento ${number}`)} onClick={() => onMove(-1)}>↑</button><button type="button" disabled={last} aria-label={t(`Move movement ${number} down`, `Bajar movimiento ${number}`)} onClick={() => onMove(1)}>↓</button><button className="danger" type="button" disabled={first && last} aria-label={t(`Remove movement ${number}`, `Quitar movimiento ${number}`)} onClick={onRemove}>×</button></div></div>;
}
