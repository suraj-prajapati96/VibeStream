package com.netflix.contentservice.model;

//Track the video processing lifecycle.
//Flow
//Pending-> Uploaded -> Encoding -> Encoded -> Ready -> Failed

public enum VideoStatus {
    PENDING, //movie add but not uploaded yet
    UPLOADED,//raw video uploaded to blob storage
    ENCODING,//FFmpeg encoding the video
    ENCODED,//Encoding complete
    READY,//HLS playlist is ready
    FAILED//Encoding failed
}
