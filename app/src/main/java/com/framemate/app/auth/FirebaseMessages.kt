package com.framemate.app.auth

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException

fun firebaseErrorMessage(error: Exception): String = when (error) {
    is IllegalAccessException -> error.message ?: "이 작업을 할 권한이 없어요."
    is FirebaseNetworkException -> "인터넷 연결을 확인하고 다시 시도해 주세요."
    is FirebaseTooManyRequestsException -> "요청이 너무 많아요. 잠시 후 다시 시도해 주세요."
    is FirebaseAuthException -> when (error.errorCode) {
        "ERROR_WEAK_PASSWORD" -> "비밀번호가 보안 조건을 충족하지 않아요. 더 긴 비밀번호를 사용해 주세요."
        "ERROR_EMAIL_ALREADY_IN_USE" -> "이미 가입한 이메일이에요. 로그인해 주세요."
        "ERROR_INVALID_EMAIL" -> "이메일 주소를 확인해 주세요."
        "ERROR_OPERATION_NOT_ALLOWED" -> "이메일·비밀번호 로그인이 활성화되어 있지 않아요."
        "ERROR_USER_DISABLED" -> "사용이 중지된 계정이에요."
        else -> "로그인에 실패했어요. 이메일과 비밀번호를 확인해 주세요."
    }
    is FirebaseFirestoreException -> when (error.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "접근 권한이 없어요. 로그인 계정과 저장소 규칙을 확인해 주세요."
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> "로그인이 만료되었어요. 다시 로그인해 주세요."
        FirebaseFirestoreException.Code.UNAVAILABLE -> "서버에 연결할 수 없어요. 인터넷 연결 후 다시 시도해 주세요."
        FirebaseFirestoreException.Code.NOT_FOUND -> "이미 삭제된 포토스팟이에요. 목록을 새로고침해 주세요."
        else -> "데이터를 처리하지 못했어요. 다시 시도해 주세요."
    }
    else -> "요청을 처리하지 못했어요. 다시 시도해 주세요."
}
