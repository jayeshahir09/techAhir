import { CountdownTimer } from './CountdownTimer';
import { OptionButton } from './OptionButton';

export function QuestionCard({
  question,
  isOpen,
  isClosed,
  selectedOption,
  correctIndex,
  disabled,
  getRemainingMs,
  onSelectOption
}) {
  if (!question) {
    return null;
  }

  return (
    <section className="card question-card">
      <div className="question-meta">
        <span className="pill">
          Question {question.questionIndex + 1} of {question.totalQuestions}
        </span>
      </div>

      <CountdownTimer
        deadlineAt={question.deadlineAt}
        durationMs={question.durationMs}
        getRemainingMs={getRemainingMs}
        isOpen={isOpen}
      />

      <h2 className="question-text">{question.text}</h2>

      <div className="options-grid">
        {question.options.map((opt, idx) => {
          const isSelected = selectedOption === idx;
          const isCorrect = isClosed && correctIndex === idx;
          const isWrongSelected = isClosed && isSelected && correctIndex !== idx;
          const isDimmed = (disabled && !isSelected && !isCorrect) || (isClosed && !isCorrect && !isSelected);

          return (
            <OptionButton
              key={idx}
              index={idx}
              text={opt}
              disabled={disabled || !onSelectOption}
              isSelected={isSelected}
              isCorrect={isCorrect}
              isWrongSelected={isWrongSelected}
              isDimmed={isDimmed}
              onSelect={onSelectOption}
            />
          );
        })}
      </div>
    </section>
  );
}
