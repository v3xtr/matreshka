package com.matreshka.media_service.internal.domain;

/**
 * State of a media item in the video processing saga.
 * PROCESSING: waiting for video-converter-worker. READY: playable. FAILED: conversion failed or timed out and was compensated.
 */
public enum MediaStatus {
    PROCESSING,
    READY,
    FAILED
}
