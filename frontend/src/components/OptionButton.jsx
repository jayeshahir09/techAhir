const LETTERS = ['A', 'B', 'C', 'D'];

export function OptionButton({
  index,
  text,
  disabled,
  isSelected,
  isCorrect,
  isWrongSelected,
  isDimmed,
  onSelect
}) {
  let stateClass = '';
  if (isCorrect) {
    stateClass = 'option-correct';
  } else if (isWrongSelected) {
    stateClass = 'option-wrong';
  } else if (isSelected) {
    stateClass = 'option-selected';
  } else if (isDimmed) {
    stateClass = 'option-dimmed';
  }

  return (
    <button
      type="button"
      className={`option-button option-color-${index} ${stateClass}`}
      disabled={disabled}
      onClick={() => onSelect(index)}
      aria-label={`Option ${LETTERS[index]}: ${text}`}
      aria-pressed={isSelected}
    >
      <span className="option-badge" aria-hidden="true">{LETTERS[index]}</span>
      <span className="option-text">{text}</span>
      {!disabled && <span className="option-keyhint" aria-hidden="true">{index + 1}</span>}
      {isCorrect && <span className="option-tag" aria-hidden="true">✓</span>}
      {isWrongSelected && <span className="option-tag" aria-hidden="true">✕</span>}
      {!isCorrect && !isWrongSelected && isSelected && (
        <span className="option-tag" aria-hidden="true">Locked</span>
      )}
    </button>
  );
}
