import json
import os
import random
import re
import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedKFold, cross_val_score
from sklearn.metrics import classification_report, confusion_matrix

random.seed(42)
np.random.seed(42)

CLASSES = ["IGNORE", "EXPENSE", "INCOME", "TRANSFER"]

BANKS = ["HDFCBK", "SBIINB", "ICICIB", "AXISBK", "KOTAKB", "CANBNK", "UNIONB", "IDFCFB", "INDUSB", "PNBSMS", "BOBSMS"]
MERCHANTS = [
    "Swiggy", "Zomato", "Corner Cafe", "FreshMart", "Blinkit", "Zepto", "Amazon", "Flipkart",
    "Uber", "Ola", "HPCL Petrol", "BPCL Fuel", "Apollo Pharmacy", "Airtel", "Jio", "Netflix",
    "Spotify", "Starbucks", "DMart", "BookMyShow", "IRCTC", "BigBasket", "Urban Threads", "City Fuels"
]
PEOPLE = ["Rahul Mehta", "Priya Sharma", "Ankit Verma", "Sneha Patel", "Amit Kumar", "Neha Singh", "Rohan Gupta"]
AMOUNTS = ["49", "120.50", "260.00", "497", "4970", "1,299.00", "2,450", "5,000.00", "12,500.50", "15,000.00", "850", "320.00"]
ACCTS = ["XX4821", "XX9012", "XX1234", "XX5678", "X*3341", "4821", "9012"]
CARDS = ["XX5678", "XX9012", "no. XX1234", "ending 4321", "ending with 8765"]
APPS = ["Google Pay", "PhonePe", "Paytm", "BHIM", "Amazon Pay", "CRED"]

def generate_dataset():
    data = []  # (text, label_idx)

    # 1. EXPENSE (label 1)
    expense_templates = [
        "Rs. {amt} debited from A/c {acc} on 12-12-26 to {m} via UPI. Ref 412345678.",
        "INR {amt} spent on your Credit Card {card} at {m} on 12-12-26. Avl bal Rs 45,000.",
        "Thank you for using your Debit Card {card} for Rs. {amt} at {m} on 12-12-26.",
        "Your A/c {acc} is debited by Rs {amt} for UPI payment to {m}.",
        "You paid ₹{amt} to {m} via {app}.",
        "Payment successful: ₹{amt} paid to {m}.",
        "{app}: Paid ₹{amt} to {m}.",
        "Rs.{amt} DR from A/c {acc} at {m}.",
        "Txn of INR {amt} deducted from A/c {acc} towards {m} POS purchase.",
        "ATM wdl of Rs {amt} from A/c {acc} on 12-12-26. Avl Bal Rs 18,200.",
        "ECom txn of Rs {amt} on Debit Card {card} at {m}.",
        "Rs. {amt} debited from A/c {acc} towards Home Loan EMI. Avail cashback offer!",
        "INR {amt} paid to {p} via UPI. Ref 99887766.",
        "Sent ₹{amt} to {p} on {app}.",
        "Auto-debit of Rs {amt} for {m} subscription from A/c {acc}.",
        "UPI/DR/3344556677/{m} Rs {amt} debited from A/c {acc}.",
        "UPI txn of Rs {amt} to {m} successful from A/c {acc}.",
        "Acct {acc} debited for Rs {amt} on 12Dec26; {m} credited."
    ]
    for _ in range(1050):
        t = random.choice(expense_templates).format(
            amt=random.choice(AMOUNTS), acc=random.choice(ACCTS), card=random.choice(CARDS),
            m=random.choice(MERCHANTS), p=random.choice(PEOPLE), app=random.choice(APPS)
        )
        data.append((t, 1))

    # 2. INCOME (label 2)
    income_templates = [
        "Your A/c {acc} is credited with INR {amt} on 12-12-26. Info: Salary.",
        "Rs. {amt} credited to A/c {acc} by {p} via UPI. Ref 55667788.",
        "{p} paid you ₹{amt} on {app}.",
        "Money received: ₹{amt} from {p} via {app}.",
        "Refund of Rs. {amt} from {m} credited to your A/c {acc}.",
        "Cashback of Rs. {amt} credited to your A/c {acc} on 12-12-26.",
        "INR {amt} deposited in A/c {acc}. Avl Bal Rs 62,400.",
        "Rs {amt} CR to A/c {acc} from {m} refund.",
        "Interest of Rs {amt} credited to your Savings A/c {acc}.",
        "You received ₹{amt} from {m} in your {app} wallet.",
        "UPI/CR/4455667788/{p} Rs {amt} credited to A/c {acc}.",
        "You've got ₹{amt} from {p} on {app}!",
        "Amt Rs {amt} credited to your A/c {acc} via IMPS."
    ]
    for _ in range(850):
        t = random.choice(income_templates).format(
            amt=random.choice(AMOUNTS), acc=random.choice(ACCTS),
            m=random.choice(MERCHANTS), p=random.choice(PEOPLE), app=random.choice(APPS)
        )
        data.append((t, 2))

    # 3. TRANSFER (label 3)
    transfer_templates = [
        "Self transfer successful: ₹{amt} transferred to your own account {acc}.",
        "Rs. {amt} transferred between your accounts from {acc} to {acc2}.",
        "Self-transfer of INR {amt} completed on {app}.",
        "Paid Rs. {amt} towards Credit Card bill for {card} from A/c {acc}.",
        "Transferred ₹{amt} to self account {acc} via {app}.",
        "Your credit card payment of Rs. {amt} for {card} has been received.",
        "Own account transfer of Rs {amt} from A/c {acc} to A/c {acc2} successful.",
        "{app}: Self transfer ₹{amt} completed."
    ]
    for _ in range(600):
        a1, a2 = random.sample(ACCTS, 2)
        t = random.choice(transfer_templates).format(
            amt=random.choice(AMOUNTS), acc=a1, acc2=a2, card=random.choice(CARDS), app=random.choice(APPS)
        )
        data.append((t, 3))

    # 4. IGNORE (label 0) — Promos, cashback offers, loan ads, OTPs, PINs, failed, collect requests, balance checks
    ignore_templates = [
        "Congratulations! Win cashback up to Rs {amt} on your next {app} UPI payment!",
        "Exclusive offer: Pay Rs {amt} on {m} and get flat 20% cashback voucher!",
        "Get instant pre-approved personal loan up to Rs 5,00,000 in 2 minutes! Apply now.",
        "You have unlocked a scratch card worth up to ₹{amt} on {app}!",
        "Special reward: Earn ₹{amt} bonus when you refer a friend to {app}.",
        "Your OTP for INR {amt} transaction on card {card} is 849201. Do not share.",
        "Do not share your UPI PIN or MPIN 4829 for Rs {amt} request.",
        "Transaction of Rs. {amt} at {m} failed due to insufficient balance.",
        "Your payment of ₹{amt} to {m} was declined. Please try again.",
        "{p} has requested ₹{amt} from you on {app}. Tap to pay.",
        "Collect request of Rs {amt} received from {m}. Approve in {app}.",
        "Reminder: Your credit card bill of Rs {amt} is due on 20 Dec. Pay now.",
        "Available balance in A/c {acc} as of today is Rs {amt}.",
        "E-mandate created for Rs {amt} on {m}. No money deducted yet.",
        "Complete your KYC to continue using {app} wallet and win ₹{amt}.",
        "Flash Sale on {m}! Flat Rs {amt} off with HDFC Credit Card.",
        "Your {app} credit score is ready! Check your Rs {amt} credit limit offer.",
        "Pay electricity bill of Rs {amt} via {app} and get assured cashback up to Rs 100.",
        "Congrats! Rs {amt} cashback is waiting for you on {app}. Claim before midnight!",
        "Flat 15% off up to Rs {amt} on {m} using {card}. Shop now!",
        "Credit Card statement for {card}: Total due Rs {amt}, Min due Rs 500.",
        "Alert: Your card {card} was declined for Rs {amt} at {m}.",
        "Get Rs {amt} instant reward on {app} when you pay your friend."
    ]
    for _ in range(1300):
        t = random.choice(ignore_templates).format(
            amt=random.choice(AMOUNTS), acc=random.choice(ACCTS), card=random.choice(CARDS),
            m=random.choice(MERCHANTS), p=random.choice(PEOPLE), app=random.choice(APPS)
        )
        data.append((t, 0))

    random.shuffle(data)
    return data

def normalize_text(s: str) -> str:
    s = s.lower()
    # Replace specific numbers with tokens so model generalizes across any amount/digits
    s = re.sub(r'(?:rs\.?|inr|₹)\s*[0-9,]+(?:\.[0-9]+)?', ' __amt__ ', s)
    s = re.sub(r'\b[0-9]{4,}\b', ' __num__ ', s)
    s = re.sub(r'\s+', ' ', s).strip()
    return s

def main():
    dataset = generate_dataset()
    texts = [normalize_text(x[0]) for x in dataset]
    labels = np.array([x[1] for x in dataset])

    vectorizer = TfidfVectorizer(
        ngram_range=(1, 2),
        min_df=2,
        max_features=2500,
        sublinear_tf=True,
        token_pattern=r'(?u)\b[a-z0-9_]{2,}\b'
    )
    X = vectorizer.fit_transform(texts)

    clf = LogisticRegression(C=1.5, max_iter=1000, class_weight="balanced")

    skf = StratifiedKFold(n_splits=5, shuffle=True, random_state=42)
    scores = cross_val_score(clf, X, labels, cv=skf, scoring="f1_macro")
    print(f"5-Fold Macro F1: {scores.mean():.4f} (+/- {scores.std():.4f})")

    clf.fit(X, labels)
    preds = clf.predict(X)
    print(classification_report(labels, preds, target_names=CLASSES))

    # Held-out unseen phrasing sanity check
    unseen = [
        ("Congrats! Rs 500 cashback waiting for you on Google Pay!", "IGNORE"),
        ("Rs. 1,450 debited from A/c XX4821 at Chai Point", "EXPENSE"),
        ("Rs 4970.00 credited to your A/c XX4821 by Rahul", "INCOME"),
        ("Self transfer of ₹3,000 to own account XX9012", "TRANSFER"),
        ("Get pre-approved loan of Rs 2,00,000 today!", "IGNORE"),
        ("Rs. 15,000 debited for Home Loan EMI. Avail offer!", "EXPENSE"),
    ]
    for msg, expected in unseen:
        vec = vectorizer.transform([normalize_text(msg)])
        probs = clf.predict_proba(vec)[0]
        pred = CLASSES[int(np.argmax(probs))]
        print(f"UNSEEN [{expected} -> {pred} ({probs.max():.2f})]: {msg}")

    # Export compact JSON model for pure-Kotlin Android inference
    vocab = {k: int(v) for k, v in vectorizer.vocabulary_.items()}
    idf = [round(float(x), 5) for x in vectorizer.idf_]
    weights = [[round(float(w), 5) for w in row] for row in clf.coef_]
    biases = [round(float(b), 5) for b in clf.intercept_]

    model_json = {
        "version": 1,
        "classes": CLASSES,
        "vocab": vocab,
        "idf": idf,
        "weights": weights,
        "biases": biases
    }

    out_path = os.path.join("app", "src", "main", "assets", "xpend_tx_model.json")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(model_json, f, separators=(",", ":"))
    print(f"Saved model to {out_path} ({os.path.getsize(out_path)} bytes), vocab={len(vocab)}")

if __name__ == "__main__":
    main()
