import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
    makePool, makeQuestions, resolveQuestionCount, subjectsFromTerms,
    type QuizAttempt, type QuizPreferences, type QuizQuestion,
} from '../shared/core';
import { isQuizAdvanceKey, quizOptionIndex, useKeyboardShortcuts } from './keyboard';
import { messageFrom, type QuizProps } from './quizShared';

export type QuizStage = 'setup' | 'active' | 'summary';

/**
 * 一轮检测的全部状态与动作：出题、作答（同步加锁，每题只记录一次）、前进与键盘快捷键。
 * 三个阶段的界面（QuizSetup／QuizActive／QuizSummary）只读取这里的状态并调用动作。
 */
export function useQuizSession({ terms, progress, audio, onPreferences, onAnswer }: QuizProps) {
    const subjects = useMemo(() => subjectsFromTerms(terms), [terms]);
    const [stage, setStage] = useState<QuizStage>('setup');
    const [preferences, setPreferences] = useState<QuizPreferences>(() => progress.quizPreferences);
    const [questions, setQuestions] = useState<QuizQuestion[]>([]);
    const [questionIndex, setQuestionIndex] = useState(0);
    const [selectedOptionID, setSelectedOptionID] = useState<number | null>(null);
    const [feedbackSelection, setFeedbackSelection] = useState('');
    const [answeredCount, setAnsweredCount] = useState(0);
    const [correctCount, setCorrectCount] = useState(0);
    const [saving, setSaving] = useState(false);
    const [starting, setStarting] = useState(false);
    const [error, setError] = useState('');
    const answerLock = useRef(false);
    const startLock = useRef(false);
    const advancedQuestionIndex = useRef<number | null>(null);
    const scrollRef = useRef<HTMLElement>(null);

    const pool = useMemo(() => makePool(terms, preferences, progress), [terms, preferences, progress]);
    const requestedCount = resolveQuestionCount(preferences.questionLength, pool.length);
    const currentQuestion = questions[questionIndex];

    const startQuiz = useCallback(async (override: Partial<QuizPreferences> = {}) => {
        if (startLock.current || saving) return;
        const nextPreferences = { ...preferences, ...override };
        const fullPool = makePool(terms, nextPreferences, progress);
        const nextCount = resolveQuestionCount(nextPreferences.questionLength, fullPool.length);
        // 到期复习：先截取最逾期的词条，再交给出题打乱顺序。
        const nextPool = nextPreferences.scope === 'due' ? fullPool.slice(0, nextCount) : fullPool;
        const nextQuestions = makeQuestions(nextPool, terms, nextCount, nextPreferences.direction);
        if (nextQuestions.length === 0) {
            setStage('setup');
            return;
        }

        startLock.current = true;
        setStarting(true);
        setError('');
        try {
            await onPreferences(nextPreferences);
            audio.stop();
            window.getSelection()?.removeAllRanges();
            setPreferences(nextPreferences);
            setQuestions(nextQuestions);
            setQuestionIndex(0);
            setSelectedOptionID(null);
            setFeedbackSelection('');
            setAnsweredCount(0);
            setCorrectCount(0);
            answerLock.current = false;
            advancedQuestionIndex.current = null;
            setStage('active');
        } catch (failure) {
            setError(messageFrom(failure, '本地记录保存失败。'));
        } finally {
            startLock.current = false;
            setStarting(false);
        }
    }, [audio.stop, onPreferences, preferences, progress, saving, terms]);

    const selectAnswer = useCallback(async (optionID: number) => {
        const question = questions[questionIndex];
        if (stage !== 'active' || !question || selectedOptionID !== null || answerLock.current || saving) return;
        if (!question.options.some(option => option.id === optionID)) return;
        // 先同步锁定，再提交；快速双击或按键也只能记录一次。
        answerLock.current = true;
        setSelectedOptionID(optionID);
        setSaving(true);
        setAnsweredCount(count => count + 1);
        if (optionID === question.correctOptionID) setCorrectCount(count => count + 1);
        const attempt: QuizAttempt = {
            id: crypto.randomUUID(), termID: question.term.id, direction: question.direction,
            selectedOptionID: optionID, correctOptionID: question.correctOptionID, answeredAt: new Date().toISOString(),
        };
        try {
            await onAnswer(attempt);
        } catch (failure) {
            setError(messageFrom(failure, '本地记录保存失败。'));
        } finally {
            setSaving(false);
        }
    }, [onAnswer, questionIndex, questions, saving, selectedOptionID, stage]);

    const advance = useCallback(() => {
        if (stage !== 'active' || selectedOptionID === null || saving
            || advancedQuestionIndex.current === questionIndex) return;
        advancedQuestionIndex.current = questionIndex;
        audio.stop();
        setFeedbackSelection('');
        window.getSelection()?.removeAllRanges();
        if (questionIndex + 1 === questions.length) {
            setStage('summary');
            return;
        }
        answerLock.current = false;
        setQuestionIndex(index => index + 1);
        setSelectedOptionID(null);
    }, [audio.stop, questionIndex, questions.length, saving, selectedOptionID, stage]);

    useKeyboardShortcuts(key => {
        if (stage !== 'active' || saving) return false;
        const optionIndex = quizOptionIndex(key);
        if (selectedOptionID === null && optionIndex !== null) {
            const option = currentQuestion?.options[optionIndex];
            if (!option) return false;
            void selectAnswer(option.id);
            return true;
        }
        if (selectedOptionID !== null && isQuizAdvanceKey(key)) {
            advance();
            return true;
        }
        return false;
    }, key => stage === 'active' && (quizOptionIndex(key) !== null || isQuizAdvanceKey(key)));

    useEffect(() => {
        if (scrollRef.current) scrollRef.current.scrollTop = 0;
    }, [questionIndex, stage]);

    useEffect(() => () => audio.stop(), [audio.stop]);

    return {
        subjects, stage, setStage, preferences, setPreferences, questions, questionIndex, selectedOptionID,
        feedbackSelection, setFeedbackSelection, answeredCount, correctCount, saving, starting, error,
        scrollRef, pool, requestedCount, currentQuestion, startQuiz, selectAnswer, advance,
    };
}

export type QuizSession = ReturnType<typeof useQuizSession>;
