const LETTERS = ['A', 'B', 'C', 'D'];

export function OptionButton({
  index,
  text,
  disabled,
  isSelected,
  isCorrect,
  isWrongSelected,
  isDimmed,
  voteCount = null,
  totalVotes = 0,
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

  const showVotes = typeof voteCount === 'number';
  const votePct = showVotes && totalVotes > 0 ? Math.round((voteCount / totalVotes) * 100) : 0;

  return (
    <button
      type="button"
      className={`option-button option-color-${index} ${stateClass}`}
      disabled={disabled}
      onClick={() => onSelect && onSelect(index)}
      aria-label={`Option ${LETTERS[index]}: ${text}`}
      aria-pressed={isSelected}
    >
      {showVotes && votePct > 0 && (
        <span
          className={`option-vote-bar ${isCorrect ? 'vote-bar-correct' : ''}`}
          style={{ width: `${votePct}%` }}
          aria-hidden="true"
        />
      )}
      <span className="option-badge" aria-hidden="true">{LETTERS[index]}</span>
      <span className="option-text">{text}</span>
      {!disabled && <span className="option-keyhint" aria-hidden="true">{index + 1}</span>}
      {showVotes && (
        <span className="option-vote-pill" aria-label={`${voteCount} votes (${votePct}%)`}>
          {votePct}% · {voteCount}
        </span>
      )}
      {isCorrect && <span className="option-tag" aria-hidden="true">✓</span>}
      {isWrongSelected && <span className="option-tag" aria-hidden="true">✕</span>}
      {!isCorrect && !isWrongSelected && isSelected && (
        <span className="option-tag" aria-hidden="true">Locked</span>
      )}
    </button>
  );
}
