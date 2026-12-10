package com.example.cloud

sealed class CloudError(val messageEn: String, val messageBn: String) : Exception(messageEn) {
    class NetworkError : CloudError("Network connection error.", "নেটওয়ার্ক সংযোগ ত্রুটি।")
    class AuthenticationError : CloudError("Authentication failed or sign-in cancelled.", "প্রমাণীকরণ ব্যর্থ হয়েছে বা সাইন-ইন বাতিল করা হয়েছে।")
    class ScopeDeclinedError : CloudError("Google Drive permission was declined.", "Google Drive অনুমতি অস্বীকার করা হয়েছে।")
    class ServerError(code: Int) : CloudError("Server error ($code).", "সার্ভার ত্রুটি ($code)।")
    class RateLimitError : CloudError("Rate limit exceeded. Please try again later.", "অনুরোধের সীমা অতিক্রম করেছে। পরে আবার চেষ্টা করুন।")
    class UnknownError(message: String?) : CloudError("Unknown error: $message", "অজানা ত্রুটি: $message")
}
