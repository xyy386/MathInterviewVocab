import type { ReactNode } from 'react';
import type {
    ProgressData, QuizAttempt, QuizDirection, QuizLength, QuizPreferences, QuizScope, SpeechSettings, Term,
} from '../shared/core';
import { AcademicCard, Icon } from './ui';
import type { AudioController } from './useAudio';

// 检测与学习记录页面共用的类型、选项与小组件。
export interface LearningProps {
    terms: Term[];
    progress: ProgressData;
    audio: AudioController;
}

export interface QuizProps extends LearningProps {
    settings: SpeechSettings;
    onPreferences: (preferences: QuizPreferences) => Promise<void>;
    onAnswer: (attempt: QuizAttempt) => Promise<void>;
}

export const directions: { value: QuizDirection; title: string }[] = [
    { value: 'zhToEn', title: '中文 → 英文' },
    { value: 'enToZh', title: '英文 → 中文' },
    { value: 'mixed', title: '双向混合' },
];

export const scopes: { value: QuizScope; title: string; icon: string }[] = [
    { value: 'important', title: '重点词汇', icon: 'bookmark.fill' },
    { value: 'all', title: '全部词汇', icon: 'square.grid.2x2' },
    { value: 'subject', title: '指定科目', icon: 'books.vertical' },
    { value: 'mistakes', title: '错题复习', icon: 'arrow.counterclockwise' },
    { value: 'favorites', title: '我的收藏', icon: 'star.fill' },
    { value: 'due', title: '到期复习', icon: 'clock' },
];

export const lengths: { value: QuizLength; title: string }[] = [
    { value: 'ten', title: '10 题' }, { value: 'twenty', title: '20 题' },
    { value: 'fifty', title: '50 题' }, { value: 'all', title: '全部' },
];

export function emptyScopeMessage(scope: QuizScope): string {
    if (scope === 'mistakes') return '答错的词汇会自动出现在这里。';
    if (scope === 'favorites') return '先在词汇详情中收藏想要练习的术语。';
    if (scope === 'due') return '暂时没有到期的词汇。答过的词会按遗忘曲线自动排进复习。';
    return '请开启“包含已经掌握的词汇”或选择其他范围。';
}

export function messageFrom(error: unknown, fallback: string): string {
    return error instanceof Error ? error.message : fallback;
}

export function SettingHeading({ title, icon }: { title: string; icon: string }) {
    return <h2 className="setting-heading"><Icon name={icon} size={13} /><span>{title}</span></h2>;
}

export function EmptyState({ title, message, icon = 'tray' }: { title: string; message: string; icon?: string }) {
    return (
        <AcademicCard className="learning-empty">
            <Icon name={icon} size={36} />
            <h2>{title}</h2>
            <p>{message}</p>
        </AcademicCard>
    );
}

/** 本地记录保存失败时显示在各阶段底部的提示。 */
export type PersistenceWarning = ReactNode;
