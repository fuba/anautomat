package dev.androiduse;

final class StepBudget {
 private long used;
 boolean exhausted(int limit){return limit>0&&used>=limit;}
 void consume(){used++;}
 void renew(){used=0;}
}
